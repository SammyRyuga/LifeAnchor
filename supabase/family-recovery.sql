begin;

-- Lock the departing membership against an in-flight question insert before
-- testing whether a starter's household is empty. The policies still authorize
-- each insert independently; this trigger serializes it with a role change.
create function lifeanchor_private.lock_question_membership() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
    perform 1 from public.lifeanchor_members
    where user_id = auth.uid() and household_id = new.household_id and role = 'asha'
    for key share;
    if not found and auth.uid() is not null then
        raise exception 'The family connection changed.' using errcode = '42501';
    end if;
    return new;
end
$$;

revoke all on function lifeanchor_private.lock_question_membership() from public, anon, authenticated;
create trigger lifeanchor_lock_lunch_membership before insert on public.lifeanchor_lunch_questions
for each row execute function lifeanchor_private.lock_question_membership();
create trigger lifeanchor_lock_shared_membership before insert on public.lifeanchor_shared_questions
for each row execute function lifeanchor_private.lock_question_membership();

create function lifeanchor_private.can_replace_family(account uuid, home uuid) returns boolean
language sql stable security invoker set search_path = ''
as $$
    select exists (select from public.lifeanchor_members
                   where user_id = account and household_id = home and role = 'asha')
       and not exists (select from public.lifeanchor_members
                       where household_id = home and user_id <> account)
       and not exists (select from public.lifeanchor_lunch_questions where household_id = home)
       and not exists (select from public.lifeanchor_shared_questions where household_id = home)
$$;

create function lifeanchor_private.family_invitation(invite_code text) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
    account uuid := auth.uid();
    old_home uuid;
    code text := lower(btrim(invite_code));
    details jsonb;
begin
    if account is null or not exists (
        select from auth.users where id = account and email_confirmed_at is not null
    ) then
        raise exception 'Sign in with a confirmed account.' using errcode = '42501';
    end if;
    if code is null or code !~ '^[0-9a-f]{32}$' then
        raise exception 'This invitation is invalid or has expired.' using errcode = '22023';
    end if;

    select household_id into old_home from public.lifeanchor_members where user_id = account;
    if old_home is not null and not lifeanchor_private.can_replace_family(account, old_home) then
        raise exception 'Your current family cannot be replaced.' using errcode = '23505';
    end if;
    select jsonb_build_object(
        'household_id', invitation.household_id,
        'display_name', owner.display_name,
        'avatar', holder.raw_user_meta_data->>'lifeanchor_avatar',
        'expires_at', floor(extract(epoch from invitation.expires_at) * 1000)::bigint,
        'role', 'priya',
        'previous_household', old_home
    ) into details
    from lifeanchor_private.invites invitation
    join public.lifeanchor_members owner
      on owner.household_id = invitation.household_id and owner.role = 'asha'
    join auth.users holder on holder.id = owner.user_id
    where invitation.token_hash = sha256(convert_to(code, 'UTF8'))
      and invitation.expires_at > statement_timestamp()
      and owner.user_id <> account
      and not exists (
          select from public.lifeanchor_members
          where household_id = invitation.household_id and role = 'priya'
      );
    if details is null then
        raise exception 'This invitation is invalid or has expired.' using errcode = '22023';
    end if;
    return details;
end
$$;

create function lifeanchor_private.change_household(
    display_name text, invite_code text, expected_household uuid, replace_household uuid
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
    account uuid := auth.uid();
    old_home uuid;
    home uuid;
    member_name text := btrim(display_name);
    code text := lower(btrim(invite_code));
begin
    if account is null or not exists (
        select from auth.users where id = account and email_confirmed_at is not null
    ) then
        raise exception 'Sign in with a confirmed account.' using errcode = '42501';
    end if;
    if member_name is null or length(member_name) not between 1 and 40 then
        raise exception 'Enter a name between 1 and 40 characters.' using errcode = '22023';
    end if;

    -- Serialize pairing and invite issuance, including requests from stable clients.
    perform pg_advisory_xact_lock(705, 1);
    select household_id into old_home from public.lifeanchor_members where user_id = account for update;
    if code is null then
        if old_home is not null then
            raise exception 'Your account is already connected to a family.' using errcode = '23505';
        end if;
        if expected_household is not null or replace_household is not null then
            raise exception 'An invitation is required.' using errcode = '22023';
        end if;
        insert into public.lifeanchor_households default values returning id into home;
        insert into public.lifeanchor_members (household_id, user_id, role, display_name)
            values (home, account, 'asha', member_name);
        return home;
    end if;

    if old_home is not null and (
        old_home is distinct from replace_household or expected_household is null
        or not lifeanchor_private.can_replace_family(account, old_home)
    ) then
        raise exception 'Your current family cannot be replaced.' using errcode = '23505';
    end if;
    if code !~ '^[0-9a-f]{32}$' or (old_home is null and replace_household is not null) then
        raise exception 'Review the invitation again.' using errcode = '22023';
    end if;

    select invitation.household_id into home from lifeanchor_private.invites invitation
    join public.lifeanchor_members owner on owner.household_id = invitation.household_id and owner.role = 'asha'
    where invitation.token_hash = sha256(convert_to(code, 'UTF8'))
      and invitation.expires_at > clock_timestamp()
      and owner.user_id <> account
      and (expected_household is null or invitation.household_id = expected_household)
      and not exists (select from public.lifeanchor_members
                      where household_id = invitation.household_id and role = 'priya');
    if home is null then
        raise exception 'This invitation is invalid or has expired.' using errcode = '22023';
    end if;

    if old_home is not null then
        delete from public.lifeanchor_households where id = old_home;
    end if;
    delete from lifeanchor_private.invites where household_id = home;
    insert into public.lifeanchor_members (household_id, user_id, role, display_name)
        values (home, account, 'priya', member_name);
    return home;
end
$$;

create or replace function lifeanchor_private.connect_household(display_name text, invite_code text)
returns void language plpgsql security definer set search_path = ''
as $$
begin
    perform lifeanchor_private.change_household(display_name, invite_code, null, null);
end
$$;

create or replace function lifeanchor_private.create_invite() returns text
language plpgsql security definer set search_path = ''
as $$
declare
    account uuid := auth.uid();
    home uuid;
    code text;
begin
    perform pg_advisory_xact_lock(705, 1);
    select household_id into home from public.lifeanchor_members where user_id = account and role = 'asha';
    if home is null then
        raise exception 'Only the person who started the household can invite someone.' using errcode = '42501';
    end if;
    if exists (select from public.lifeanchor_members where household_id = home and role = 'priya') then
        raise exception 'Your trusted person is already connected.' using errcode = '23505';
    end if;
    code := replace(gen_random_uuid()::text, '-', '');
    insert into lifeanchor_private.invites (household_id, token_hash, expires_at)
        values (home, sha256(convert_to(code, 'UTF8')), clock_timestamp() + interval '24 hours')
        on conflict (household_id) do update
        set token_hash = excluded.token_hash, expires_at = excluded.expires_at;
    return code;
end
$$;

create function public.lifeanchor_family_invitation(invite_code text)
returns jsonb language sql stable security invoker set search_path = ''
as $$ select lifeanchor_private.family_invitation(invite_code) $$;

create function public.lifeanchor_change_household(
    display_name text, invite_code text, expected_household uuid, replace_household uuid
) returns uuid language plpgsql security invoker set search_path = ''
as $$
begin
    if invite_code is not null and expected_household is null then
        raise exception 'Review the invitation before joining.' using errcode = '22023';
    end if;
    return lifeanchor_private.change_household(display_name, invite_code, expected_household, replace_household);
end
$$;

revoke all on function lifeanchor_private.can_replace_family(uuid, uuid),
    lifeanchor_private.family_invitation(text),
    lifeanchor_private.change_household(text, text, uuid, uuid),
    public.lifeanchor_family_invitation(text),
    public.lifeanchor_change_household(text, text, uuid, uuid) from public, anon, authenticated;
grant execute on function lifeanchor_private.family_invitation(text),
    lifeanchor_private.change_household(text, text, uuid, uuid),
    public.lifeanchor_family_invitation(text),
    public.lifeanchor_change_household(text, text, uuid, uuid) to authenticated;

create function lifeanchor_private.family_partner() returns text
language sql stable security definer set search_path = ''
as $$
    select partner.display_name
    from public.lifeanchor_members member
    join public.lifeanchor_members partner on partner.household_id = member.household_id
        and partner.user_id <> member.user_id
    where member.user_id = auth.uid()
$$;

create function public.lifeanchor_family_partner() returns text
language sql stable security invoker set search_path = ''
as $$ select lifeanchor_private.family_partner() $$;

revoke all on function lifeanchor_private.family_partner(), public.lifeanchor_family_partner()
    from public, anon, authenticated;
grant execute on function lifeanchor_private.family_partner(), public.lifeanchor_family_partner() to authenticated;

notify pgrst, 'reload schema';
commit;
