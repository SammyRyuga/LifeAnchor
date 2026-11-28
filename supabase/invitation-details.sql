begin;

create function lifeanchor_private.invitation_details(invite_code text)
returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
    inviter_name text := lifeanchor_private.preview_invitation(invite_code);
    code text := lower(btrim(invite_code));
    preset text;
    expiration timestamptz;
begin
    select account.raw_user_meta_data->>'lifeanchor_avatar', invitation.expires_at
      into strict preset, expiration
    from lifeanchor_private.invites as invitation
    join public.lifeanchor_members as owner
      on owner.household_id = invitation.household_id and owner.role = 'asha'
    join auth.users as account on account.id = owner.user_id
    where invitation.token_hash = sha256(convert_to(code, 'UTF8'));

    if preset is null or preset not in ('sunrise', 'meadow', 'sky', 'peach', 'indigo', 'rose') then
        preset := 'sunrise';
    end if;
    return jsonb_build_object(
        'display_name', inviter_name,
        'avatar', preset,
        'expires_at', floor(extract(epoch from expiration) * 1000)::bigint
    );
end
$$;

create function public.lifeanchor_invitation_details(invite_code text)
returns jsonb language sql stable security invoker set search_path = ''
as $$ select lifeanchor_private.invitation_details(invite_code) $$;

revoke execute on function lifeanchor_private.invitation_details(text),
    public.lifeanchor_invitation_details(text) from public, anon, authenticated;
grant execute on function lifeanchor_private.invitation_details(text),
    public.lifeanchor_invitation_details(text) to authenticated;

commit;
