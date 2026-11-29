\set ON_ERROR_STOP on
\ir lunch-sharing.sql
\ir ../supabase/family-recovery.sql

insert into auth.users (id)
select ('00000000-0000-0000-0000-' || lpad(n::text, 12, '0'))::uuid
from generate_series(11, 17) n;

set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000011';
select public.lifeanchor_change_household('Starter', null, null, null) as recipient_home \gset
select public.lifeanchor_create_invite() as recipient_code \gset
select set_config('test.recipient_code', :'recipient_code', false);
select set_config('test.recipient_home', :'recipient_home', false);

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000012';
select public.lifeanchor_change_household('Helper', null, null, null) as old_home \gset
select public.lifeanchor_create_invite() as old_code \gset
select set_config('test.old_home', :'old_home', false);
select set_config('test.old_code', :'old_code', false);

do $$
declare
    code text := current_setting('test.recipient_code');
    target uuid := current_setting('test.recipient_home')::uuid;
    origin uuid := current_setting('test.old_home')::uuid;
    preview jsonb := public.lifeanchor_family_invitation(code);
begin
    if preview->>'role' <> 'priya' or preview->>'household_id' <> target::text
        or preview->>'display_name' <> 'Starter' or preview->>'previous_household' <> origin::text
        or preview->>'expires_at' is null then raise exception 'Wrong invitation preview'; end if;
    begin
        perform public.lifeanchor_family_invitation(current_setting('test.old_code'));
        raise exception 'Self invitation worked';
    exception when invalid_parameter_value then null; end;
    begin
        perform public.lifeanchor_change_household('Helper', code, target, null);
        raise exception 'Replacement without consent worked';
    exception when unique_violation then null; end;
    begin
        perform public.lifeanchor_change_household('Helper', code, target, target);
        raise exception 'Replacement with stale departing household worked';
    exception when unique_violation then null; end;
    begin
        perform public.lifeanchor_change_household('Helper', code, origin, origin);
        raise exception 'Wrong destination worked';
    exception when invalid_parameter_value then null; end;
    if not exists (select from public.lifeanchor_members where household_id = origin and role = 'asha') then
        raise exception 'Failed switches changed the original membership';
    end if;
    if public.lifeanchor_change_household('Helper', code, target, origin) <> target then
        raise exception 'Replacement returned the wrong household';
    end if;
    if not exists (select from public.lifeanchor_members where household_id = target and role = 'priya'
                       and user_id = auth.uid()) then raise exception 'Replacement did not join as the same user'; end if;
    if public.lifeanchor_family_partner() is distinct from 'Starter' then
        raise exception 'Helper cannot read the correct partner name';
    end if;
    begin
        perform public.lifeanchor_change_household('Helper', code, target, origin);
        raise exception 'Duplicate join worked';
    exception when unique_violation then null; end;
end $$;

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000011';
insert into public.lifeanchor_shared_questions(household_id, household_day, question_key, question_text, sharing_confirmed)
values (:'recipient_home', (statement_timestamp() at time zone 'Asia/Kolkata')::date, 'memory:glasses', 'Where are my glasses?', true);
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000012';
insert into public.lifeanchor_shared_replies(question_id, answer_text)
select id, 'On the table.' from public.lifeanchor_shared_questions where question_key = 'memory:glasses';
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000011';
do $$
begin
    if not exists (select from public.lifeanchor_shared_replies where source_name = 'Helper'
        and answer_text = 'On the table.' and reported_at is not null) then
        raise exception 'The recovered helper reply did not retain its attribution';
    end if;
end $$;

reset role;
do $$
begin
    if exists (select from public.lifeanchor_households where id = current_setting('test.old_home')::uuid)
        or exists (select from lifeanchor_private.invites where household_id in
            (current_setting('test.old_home')::uuid, current_setting('test.recipient_home')::uuid))
        then raise exception 'Closed household or consumed invitations survived'; end if;
end $$;

set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000013';
select public.lifeanchor_change_household('New starter', null, null, null) as other_home \gset
select public.lifeanchor_create_invite() as other_code \gset
select set_config('test.other_code', :'other_code', false);
select set_config('test.other_home', :'other_home', false);

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000011';
do $$
begin
    if public.lifeanchor_family_partner() is distinct from 'Helper' then
        raise exception 'Starter cannot read the correct partner name';
    end if;
    begin
        perform public.lifeanchor_family_invitation(current_setting('test.other_code'));
        raise exception 'Paired starter could abandon a connected helper';
    exception when unique_violation then null; end;
end $$;

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000014';
select public.lifeanchor_change_household('Has history', null, null, null) as history_home \gset
insert into public.lifeanchor_shared_questions(household_id, household_day, question_key, question_text, sharing_confirmed)
values (:'history_home', (statement_timestamp() at time zone 'Asia/Kolkata')::date, 'memory:key', 'Where is my key?', true);
do $$
begin
    begin
        perform public.lifeanchor_change_household('History', current_setting('test.other_code'),
            current_setting('test.other_home')::uuid, (select household_id from public.lifeanchor_members));
        raise exception 'Unpaired household with history was removed';
    exception when unique_violation then null; end;
    if (select count(*) from public.lifeanchor_shared_questions) <> 1 then
        raise exception 'Blocked switch lost history';
    end if;
end $$;

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000015';
do $$
declare
    code text := current_setting('test.other_code');
    target uuid := current_setting('test.other_home')::uuid;
begin
    if exists (select from public.lifeanchor_shared_questions) then raise exception 'Other account saw history'; end if;
    if public.lifeanchor_family_partner() is not null then raise exception 'Other account saw a partner'; end if;
    if public.lifeanchor_family_invitation(code)->>'previous_household' is not null then
        raise exception 'New helper was marked as replacing a family';
    end if;
    if public.lifeanchor_change_household('New helper', code, target, null) <> target then
        raise exception 'Standalone join failed';
    end if;
end $$;

reset role;
set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000016';
select public.lifeanchor_change_household('Expired starter', null, null, null) as expired_home \gset
select public.lifeanchor_create_invite() as expired_code \gset
select set_config('test.expired_code', :'expired_code', false);
reset role;
update lifeanchor_private.invites set expires_at = clock_timestamp() - interval '1 minute'
where household_id = :'expired_home';
set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000017';
do $$
begin
    begin
        perform public.lifeanchor_family_invitation(current_setting('test.expired_code'));
        raise exception 'Expired invitation was accepted';
    exception when invalid_parameter_value then null; end;
end $$;
reset role;

set role anon;
do $$
begin
    begin
        perform public.lifeanchor_family_invitation(current_setting('test.other_code'));
        raise exception 'Anonymous caller previewed a family';
    exception when insufficient_privilege then null; end;
end $$;
reset role;

\echo 'PASS family recovery: preview, explicit consent, rollback, role, invitation invalidation, history, RLS, and fresh join'

\ir ../supabase/family-recovery-rollback.sql
do $$
begin
    if to_regprocedure('public.lifeanchor_change_household(text,text,uuid,uuid)') is not null
        or to_regprocedure('public.lifeanchor_connect_household(text,text)') is null then
        raise exception 'Rollback did not restore the stable API';
    end if;
    if not exists (select from public.lifeanchor_members
        where user_id = '00000000-0000-0000-0000-000000000012' and role = 'priya') then
        raise exception 'Rollback undid a confirmed household transition';
    end if;
end $$;
\echo 'PASS rollback: stable API restored and confirmed memberships preserved'
