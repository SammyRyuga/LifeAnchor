-- Apply to a dedicated Life Anchor database after Supabase Auth is available.
begin;

create table public.lifeanchor_households (
    id uuid primary key default gen_random_uuid()
);

create table public.lifeanchor_members (
    household_id uuid not null references public.lifeanchor_households on delete cascade,
    user_id uuid not null references auth.users on delete cascade,
    role text not null check (role in ('asha', 'priya')),
    primary key (household_id, role),
    unique (household_id, user_id)
);

create index lifeanchor_members_by_user on public.lifeanchor_members (user_id);

create table public.lifeanchor_lunch_questions (
    id uuid primary key default gen_random_uuid(),
    household_id uuid not null references public.lifeanchor_households on delete cascade,
    asked_by uuid not null default auth.uid() references auth.users on delete cascade,
    asked_at timestamptz not null default statement_timestamp(),
    household_day date not null,
    language text not null check (language in ('en', 'hi')),
    sharing_confirmed boolean not null check (sharing_confirmed),
    unique (household_id, household_day)
);

create table public.lifeanchor_lunch_replies (
    question_id uuid primary key references public.lifeanchor_lunch_questions on delete cascade,
    reported_by uuid not null default auth.uid() references auth.users on delete cascade,
    reported_at timestamptz not null default statement_timestamp(),
    source_name text generated always as ('Priya'::text) stored,
    outcome text not null check (outcome in ('confirmed', 'unconfirmed')),
    lunch_time time without time zone,
    check (
        (outcome = 'confirmed' and lunch_time is not null
            and lunch_time < time '24:00' and extract(second from lunch_time) = 0)
        or (outcome = 'unconfirmed' and lunch_time is null)
    )
);

alter table public.lifeanchor_households enable row level security;
alter table public.lifeanchor_members enable row level security;
alter table public.lifeanchor_lunch_questions enable row level security;
alter table public.lifeanchor_lunch_replies enable row level security;

revoke all on public.lifeanchor_households, public.lifeanchor_members,
    public.lifeanchor_lunch_questions, public.lifeanchor_lunch_replies from public, anon, authenticated;

grant select on public.lifeanchor_members, public.lifeanchor_lunch_questions,
    public.lifeanchor_lunch_replies to authenticated;
grant insert (household_id, household_day, language, sharing_confirmed) on public.lifeanchor_lunch_questions to authenticated;
grant insert (question_id, outcome, lunch_time) on public.lifeanchor_lunch_replies to authenticated;

create policy member_reads_own_membership on public.lifeanchor_members
    for select to authenticated
    using (user_id = (select auth.uid()));

create policy member_reads_household_questions on public.lifeanchor_lunch_questions
    for select to authenticated
    using (exists (
        select 1 from public.lifeanchor_members as member
        where member.household_id = lifeanchor_lunch_questions.household_id
            and member.user_id = (select auth.uid())
    ));

create policy asha_shares_own_question on public.lifeanchor_lunch_questions
    for insert to authenticated
    with check (
        asked_by = (select auth.uid())
        and sharing_confirmed
        and household_day = (statement_timestamp() at time zone 'Asia/Kolkata')::date
        and exists (
            select 1 from public.lifeanchor_members as member
            where member.household_id = lifeanchor_lunch_questions.household_id
                and member.user_id = (select auth.uid())
                and member.role = 'asha'
        )
    );

create policy member_reads_household_replies on public.lifeanchor_lunch_replies
    for select to authenticated
    using (exists (
        select 1 from public.lifeanchor_lunch_questions as question
        where question.id = lifeanchor_lunch_replies.question_id
    ));

create policy priya_replies_to_household_question on public.lifeanchor_lunch_replies
    for insert to authenticated
    with check (
        reported_by = (select auth.uid())
        and exists (
            select 1 from public.lifeanchor_lunch_questions as question
            join public.lifeanchor_members as member on member.household_id = question.household_id
            where question.id = lifeanchor_lunch_replies.question_id
                and member.user_id = (select auth.uid())
                and member.role = 'priya'
                and (
                    lifeanchor_lunch_replies.lunch_time is null
                    or ((question.household_day + lifeanchor_lunch_replies.lunch_time) at time zone 'Asia/Kolkata')
                        <= statement_timestamp()
                )
        )
    );

commit;
