begin;

create table public.lifeanchor_shared_questions (
    id uuid primary key default gen_random_uuid(),
    household_id uuid not null references public.lifeanchor_households on delete cascade,
    household_day date not null,
    question_key text not null check (
        length(question_key) between 1 and 330 and (
            question_key in ('appointments', 'appointment:next', 'meal:BREAKFAST', 'meal:DINNER')
            or question_key like 'memory:%'
        )
    ),
    question_text text not null check (length(btrim(question_text)) between 1 and 300),
    asked_by uuid not null default auth.uid() references auth.users on delete cascade,
    asked_at timestamptz not null default statement_timestamp(),
    sharing_confirmed boolean not null check (sharing_confirmed),
    unique (household_id, household_day, question_key)
);

create table public.lifeanchor_shared_replies (
    question_id uuid primary key references public.lifeanchor_shared_questions on delete cascade,
    answer_text text check (answer_text is null or length(btrim(answer_text)) between 1 and 480),
    reported_by uuid not null default auth.uid() references auth.users on delete cascade,
    reported_at timestamptz not null default statement_timestamp(),
    source_name text not null
);

alter table public.lifeanchor_shared_questions enable row level security;
alter table public.lifeanchor_shared_replies enable row level security;
revoke all on public.lifeanchor_shared_questions, public.lifeanchor_shared_replies from public, anon, authenticated;
grant select on public.lifeanchor_shared_questions, public.lifeanchor_shared_replies to authenticated;
grant insert (household_id, household_day, question_key, question_text, sharing_confirmed)
    on public.lifeanchor_shared_questions to authenticated;
grant insert (question_id, answer_text) on public.lifeanchor_shared_replies to authenticated;

create policy member_reads_shared_questions on public.lifeanchor_shared_questions
    for select to authenticated
    using (exists (
        select 1 from public.lifeanchor_members as member
        where member.household_id = lifeanchor_shared_questions.household_id
            and member.user_id = (select auth.uid())
    ));

create policy starter_sends_shared_question on public.lifeanchor_shared_questions
    for insert to authenticated
    with check (
        asked_by = (select auth.uid())
        and sharing_confirmed
        and household_day = (statement_timestamp() at time zone 'Asia/Kolkata')::date
        and exists (
            select 1 from public.lifeanchor_members as member
            where member.household_id = lifeanchor_shared_questions.household_id
                and member.user_id = (select auth.uid()) and member.role = 'asha'
        )
    );

create policy member_reads_shared_replies on public.lifeanchor_shared_replies
    for select to authenticated
    using (exists (
        select 1 from public.lifeanchor_shared_questions as question
        where question.id = lifeanchor_shared_replies.question_id
    ));

create policy trusted_person_saves_shared_reply on public.lifeanchor_shared_replies
    for insert to authenticated
    with check (
        reported_by = (select auth.uid())
        and exists (
            select 1 from public.lifeanchor_shared_questions as question
            join public.lifeanchor_members as member on member.household_id = question.household_id
            where question.id = lifeanchor_shared_replies.question_id
                and member.user_id = (select auth.uid()) and member.role = 'priya'
        )
    );

create function public.lifeanchor_set_shared_reply_source() returns trigger
language plpgsql security invoker set search_path = ''
as $$
begin
    select member.display_name into new.source_name
    from public.lifeanchor_members as member
    join public.lifeanchor_shared_questions as question on question.household_id = member.household_id
    where question.id = new.question_id and member.user_id = new.reported_by and member.role = 'priya';
    return new;
end
$$;

revoke execute on function public.lifeanchor_set_shared_reply_source() from public, authenticated, anon;
create trigger lifeanchor_set_shared_reply_source
before insert on public.lifeanchor_shared_replies
for each row execute function public.lifeanchor_set_shared_reply_source();

commit;
