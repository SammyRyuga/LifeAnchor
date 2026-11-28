-- Run in a disposable PostgreSQL database. The Auth stub maps test claims to UUIDs.
\set ON_ERROR_STOP on
create role anon;
create role authenticated;
create schema auth;
create table auth.users (id uuid primary key, email_confirmed_at timestamptz default now());
create function auth.uid() returns uuid language sql stable
    as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
grant usage on schema auth to anon, authenticated;

\ir ../supabase/lunch-sharing.sql

insert into auth.users (id) values
    ('00000000-0000-0000-0000-000000000001'),
    ('00000000-0000-0000-0000-000000000002'),
    ('00000000-0000-0000-0000-000000000003'),
    ('00000000-0000-0000-0000-000000000004'),
    ('00000000-0000-0000-0000-000000000005'),
    ('00000000-0000-0000-0000-000000000006');
insert into public.lifeanchor_households (id) values
    ('10000000-0000-0000-0000-000000000001'),
    ('10000000-0000-0000-0000-000000000002');
insert into public.lifeanchor_members values
    ('10000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', 'asha'),
    ('10000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000002', 'priya'),
    ('10000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000003', 'priya');

\ir ../supabase/household-names.sql
update public.lifeanchor_members set display_name = 'Nila'
    where user_id = '00000000-0000-0000-0000-000000000002';

\ir ../supabase/household-pairing.sql
\ir ../supabase/invitation-preview.sql

set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000001';
do $$
begin
    begin
        insert into public.lifeanchor_lunch_questions (household_id, household_day, language, sharing_confirmed)
            values ('10000000-0000-0000-0000-000000000001',
                (statement_timestamp() at time zone 'Asia/Kolkata')::date, 'en', false);
        raise exception 'Asha shared without confirming';
    exception when insufficient_privilege then null; end;

    begin
        insert into public.lifeanchor_lunch_questions (household_id, household_day, language, sharing_confirmed)
            values ('10000000-0000-0000-0000-000000000001',
                (statement_timestamp() at time zone 'Asia/Kolkata')::date - 1, 'en', true);
        raise exception 'The database accepted sharing across midnight';
    exception when insufficient_privilege then null; end;

    if exists (select from public.lifeanchor_lunch_questions) then
        raise exception 'Declined sharing left a record';
    end if;
end $$;

insert into public.lifeanchor_lunch_questions (household_id, household_day, language, sharing_confirmed)
    values ('10000000-0000-0000-0000-000000000001',
        (statement_timestamp() at time zone 'Asia/Kolkata')::date, 'en', true);
do $$
begin
    if (select household_day from public.lifeanchor_lunch_questions) is distinct from
        (statement_timestamp() at time zone 'Asia/Kolkata')::date then
        raise exception 'Question uses the wrong household date';
    end if;
    begin
        insert into public.lifeanchor_lunch_questions (household_id, household_day, language, sharing_confirmed)
            values ('10000000-0000-0000-0000-000000000001',
                (statement_timestamp() at time zone 'Asia/Kolkata')::date, 'en', true);
        raise exception 'Duplicate daily question was accepted';
    exception when unique_violation then null; end;
    begin
        insert into public.lifeanchor_lunch_replies (question_id, outcome)
            select id, 'unconfirmed' from public.lifeanchor_lunch_questions;
        raise exception 'Asha was able to attribute a reply to Priya';
    exception when insufficient_privilege then null; end;
end $$;

reset role;
select set_config('lifeanchor.test_question', id::text, false)
    from public.lifeanchor_lunch_questions;
-- Include a historical record and a future-dated fixture to check IST day boundaries.
insert into public.lifeanchor_lunch_questions (household_id, asked_by, household_day, language, sharing_confirmed)
    select '10000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001',
        (statement_timestamp() at time zone 'Asia/Kolkata')::date + offset_days, 'en', true
    from (values (-1), (1)) as sample(offset_days);

set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000002';
do $$
declare
    today date := (statement_timestamp() at time zone 'Asia/Kolkata')::date;
    selected uuid;
begin
    if (select count(*) from public.lifeanchor_lunch_questions) <> 3 then
        raise exception 'Priya cannot see her household requests';
    end if;
    begin
        insert into public.lifeanchor_lunch_questions (household_id, household_day, language, sharing_confirmed)
            values ('10000000-0000-0000-0000-000000000001', today, 'en', true);
        raise exception 'Priya was able to share as Asha';
    exception when insufficient_privilege then null; end;

    select id into strict selected from public.lifeanchor_lunch_questions where household_day = today + 1;
    begin
        insert into public.lifeanchor_lunch_replies (question_id, outcome, lunch_time)
            values (selected, 'confirmed', time '00:00');
        raise exception 'A future lunch was accepted';
    exception when insufficient_privilege then null; end;

    select id into strict selected from public.lifeanchor_lunch_questions where household_day = today;
    insert into public.lifeanchor_lunch_replies (question_id, outcome, lunch_time)
        values (selected, 'confirmed', time '00:00');
    begin
        insert into public.lifeanchor_lunch_replies (question_id, outcome) values (selected, 'unconfirmed');
        raise exception 'A duplicate reply was accepted';
    exception when unique_violation then null; end;
    begin
        update public.lifeanchor_lunch_replies set outcome = 'unconfirmed' where question_id = selected;
        raise exception 'A saved receipt could be edited directly';
    exception when insufficient_privilege then null; end;

    select id into strict selected from public.lifeanchor_lunch_questions where household_day = today - 1;
    begin
        insert into public.lifeanchor_lunch_replies (question_id, outcome, lunch_time)
            values (selected, 'unconfirmed', time '13:00');
        raise exception 'An unconfirmed reply accepted a lunch time';
    exception when check_violation then null; end;
    insert into public.lifeanchor_lunch_replies (question_id, outcome) values (selected, 'unconfirmed');
end $$;

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000001';
do $$
begin
    if not exists (
        select from public.lifeanchor_lunch_replies
        where outcome = 'confirmed' and lunch_time = time '00:00'
            and source_name = 'Nila' and reported_at is not null
            and reported_by = '00000000-0000-0000-0000-000000000002'
    ) or not exists (
        select from public.lifeanchor_lunch_replies where outcome = 'unconfirmed' and lunch_time is null
    ) or (select count(*) from public.lifeanchor_lunch_replies) <> 2 then
        raise exception 'Asha cannot see both distinct, attributed outcomes';
    end if;
end $$;

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000003';
do $$
begin
    if exists (select from public.lifeanchor_lunch_questions)
        or exists (select from public.lifeanchor_lunch_replies) then
        raise exception 'Another household can read the lunch flow';
    end if;
    begin
        insert into public.lifeanchor_lunch_replies (question_id, outcome)
            values (current_setting('lifeanchor.test_question')::uuid, 'unconfirmed');
        raise exception 'Another household could reply directly to the question ID';
    exception when insufficient_privilege then null; end;
end $$;

reset role;
set role anon;
do $$
begin
    begin
        perform 1 from public.lifeanchor_lunch_questions;
        raise exception 'Signed-out users can access lunch requests';
    exception when insufficient_privilege then null; end;
end $$;
reset role;

\echo PASS consent, roles, household isolation, IST day, elapsed time, attribution, uncertainty and duplicate replies

insert into auth.users (id, email_confirmed_at)
values ('00000000-0000-0000-0000-000000000007', null);

set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000004';
do $$
begin
    perform public.lifeanchor_connect_household('Mira');
    perform set_config('lifeanchor.test_invitation', public.lifeanchor_create_invite(), false);
    if (select display_name from public.lifeanchor_members) is distinct from 'Mira' then
        raise exception 'Household creation did not save the account name';
    end if;
end
$$;

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000007';
do $$
begin
    begin
        perform public.lifeanchor_preview_invitation(current_setting('lifeanchor.test_invitation'));
        raise exception 'An unconfirmed account could read the inviter';
    exception when insufficient_privilege then null; end;
end
$$;

reset role;
set role anon;
do $$
begin
    begin
        perform public.lifeanchor_preview_invitation(current_setting('lifeanchor.test_invitation'));
        raise exception 'A signed-out user could read the inviter';
    exception when insufficient_privilege then null; end;
end
$$;
reset role;

update lifeanchor_private.invites set expires_at = statement_timestamp() - interval '1 minute'
where token_hash = sha256(convert_to(current_setting('lifeanchor.test_invitation'), 'UTF8'));

set role authenticated;
set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000005';
do $$
begin
    begin
        perform public.lifeanchor_preview_invitation(current_setting('lifeanchor.test_invitation'));
        raise exception 'An expired invitation exposed the inviter';
    exception when invalid_parameter_value then null; end;
end
$$;
reset role;

update lifeanchor_private.invites set expires_at = statement_timestamp() + interval '1 hour'
where token_hash = sha256(convert_to(current_setting('lifeanchor.test_invitation'), 'UTF8'));

set role authenticated;
do $$
begin
    if public.lifeanchor_preview_invitation(current_setting('lifeanchor.test_invitation')) is distinct from 'Mira'
        or exists (select from public.lifeanchor_members) then
        raise exception 'Preview returned the wrong inviter or created a membership';
    end if;
    perform public.lifeanchor_connect_household('Anil', current_setting('lifeanchor.test_invitation'));
    if (select role from public.lifeanchor_members) is distinct from 'priya' then
        raise exception 'Joining with an invitation assigned the wrong role';
    end if;
    begin
        perform public.lifeanchor_create_invite();
        raise exception 'A trusted person could issue a new invitation';
    exception when insufficient_privilege then null; end;
end
$$;

set request.jwt.claim.sub = '00000000-0000-0000-0000-000000000006';
do $$
begin
    begin
        perform public.lifeanchor_preview_invitation(current_setting('lifeanchor.test_invitation'));
        raise exception 'A redeemed invitation still exposed the inviter';
    exception when invalid_parameter_value then null; end;
    begin
        perform public.lifeanchor_connect_household('Other', current_setting('lifeanchor.test_invitation'));
        raise exception 'A redeemed invitation was accepted again';
    exception when invalid_parameter_value then null; end;
    if exists (select from public.lifeanchor_members) then
        raise exception 'A replay created a membership';
    end if;
end
$$;
reset role;

\echo PASS confirmed account pairing, read-only invitation previews, expiry, one-use invitations, and role enforcement
