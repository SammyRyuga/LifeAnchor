begin;

create unique index lifeanchor_one_household_per_user on public.lifeanchor_members (user_id);
drop index public.lifeanchor_members_by_user;

create schema lifeanchor_private;
revoke all on schema lifeanchor_private from public;
grant usage on schema lifeanchor_private to authenticated;

create table lifeanchor_private.invites (
    household_id uuid primary key references public.lifeanchor_households on delete cascade,
    token_hash bytea not null unique,
    expires_at timestamptz not null
);

create function lifeanchor_private.connect_household(display_name text, invite_code text)
returns void
language plpgsql security definer set search_path = ''
as $$
declare
    account uuid := auth.uid();
    home uuid;
    member_name text := btrim(display_name);
    code text := lower(btrim(invite_code));
begin
    if account is null or not exists (
        select 1 from auth.users where id = account and email_confirmed_at is not null
    ) then
        raise exception 'Sign in with a confirmed account.' using errcode = '42501';
    end if;
    if member_name is null or length(member_name) not between 1 and 40 then
        raise exception 'Enter a name between 1 and 40 characters.' using errcode = '22023';
    end if;

    perform pg_advisory_xact_lock(hashtextextended(account::text, 705));
    if exists (select from public.lifeanchor_members where user_id = account) then
        raise exception 'Your account is already connected to a household.' using errcode = '23505';
    end if;

    if code is null then
        insert into public.lifeanchor_households default values returning id into home;
        insert into public.lifeanchor_members (household_id, user_id, role, display_name)
            values (home, account, 'asha', member_name);
        return;
    end if;

    if code !~ '^[0-9a-f]{32}$' then
        raise exception 'This invitation is invalid or has expired.' using errcode = '22023';
    end if;
    delete from lifeanchor_private.invites
        where token_hash = sha256(convert_to(code, 'UTF8')) and expires_at > statement_timestamp()
        returning household_id into home;
    if home is null then
        raise exception 'This invitation is invalid or has expired.' using errcode = '22023';
    end if;

    insert into public.lifeanchor_members (household_id, user_id, role, display_name)
        values (home, account, 'priya', member_name);
end
$$;

create function lifeanchor_private.create_invite() returns text
language plpgsql security definer set search_path = ''
as $$
declare
    account uuid := auth.uid();
    home uuid;
    code text;
begin
    select household_id into home from public.lifeanchor_members
        where user_id = account and role = 'asha';
    if home is null then
        raise exception 'Only the person who started the household can invite someone.' using errcode = '42501';
    end if;

    if exists (select from public.lifeanchor_members where household_id = home and role = 'priya') then
        raise exception 'Your trusted person is already connected.' using errcode = '23505';
    end if;

    code := replace(gen_random_uuid()::text, '-', '');
    insert into lifeanchor_private.invites (household_id, token_hash, expires_at)
        values (home, sha256(convert_to(code, 'UTF8')), statement_timestamp() + interval '24 hours')
        on conflict (household_id) do update
        set token_hash = excluded.token_hash, expires_at = excluded.expires_at;
    return code;
end
$$;

create function public.lifeanchor_connect_household(display_name text, invite_code text default null)
returns void language sql security invoker set search_path = ''
as $$ select lifeanchor_private.connect_household(display_name, invite_code) $$;

create function public.lifeanchor_create_invite()
returns text language sql security invoker set search_path = ''
as $$ select lifeanchor_private.create_invite() $$;

revoke execute on function lifeanchor_private.connect_household(text, text), lifeanchor_private.create_invite(),
    public.lifeanchor_connect_household(text, text), public.lifeanchor_create_invite() from public, anon, authenticated;
grant execute on function lifeanchor_private.connect_household(text, text), lifeanchor_private.create_invite(),
    public.lifeanchor_connect_household(text, text), public.lifeanchor_create_invite() to authenticated;

commit;
