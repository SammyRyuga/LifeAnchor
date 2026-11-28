begin;

create function lifeanchor_private.preview_invitation(invite_code text)
returns text
language plpgsql stable security definer set search_path = ''
as $$
declare
    account uuid := auth.uid();
    code text := lower(btrim(invite_code));
    inviter_name text;
begin
    if account is null or not exists (
        select 1 from auth.users where id = account and email_confirmed_at is not null
    ) then
        raise exception 'Sign in with a confirmed account.' using errcode = '42501';
    end if;
    if exists (select 1 from public.lifeanchor_members where user_id = account) then
        raise exception 'Your account is already connected to a family.' using errcode = '23505';
    end if;
    if code is null or code !~ '^[0-9a-f]{32}$' then
        raise exception 'This invitation is invalid or has expired.' using errcode = '22023';
    end if;

    select owner.display_name into inviter_name
    from lifeanchor_private.invites as invitation
    join public.lifeanchor_members as owner
      on owner.household_id = invitation.household_id and owner.role = 'asha'
    where invitation.token_hash = sha256(convert_to(code, 'UTF8'))
      and invitation.expires_at > statement_timestamp()
      and not exists (
          select 1 from public.lifeanchor_members as recipient
          where recipient.household_id = invitation.household_id and recipient.role = 'priya'
      );
    if inviter_name is null then
        raise exception 'This invitation is invalid or has expired.' using errcode = '22023';
    end if;
    return inviter_name;
end
$$;

create function public.lifeanchor_preview_invitation(invite_code text)
returns text language sql stable security invoker set search_path = ''
as $$ select lifeanchor_private.preview_invitation(invite_code) $$;

revoke execute on function lifeanchor_private.preview_invitation(text),
    public.lifeanchor_preview_invitation(text) from public, anon, authenticated;
grant execute on function lifeanchor_private.preview_invitation(text),
    public.lifeanchor_preview_invitation(text) to authenticated;

commit;
