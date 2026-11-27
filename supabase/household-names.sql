begin;

alter table public.lifeanchor_members add column display_name text;
update public.lifeanchor_members
set display_name = case role when 'asha' then 'Asha' else 'Priya' end;
alter table public.lifeanchor_members
    alter column display_name set not null,
    add constraint lifeanchor_member_display_name check (length(btrim(display_name)) between 1 and 40);

alter table public.lifeanchor_lunch_replies
    alter column source_name drop expression,
    alter column source_name set not null;

create function public.lifeanchor_set_reply_source() returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
begin
    select btrim(member.display_name) into new.source_name
    from public.lifeanchor_members as member
    join public.lifeanchor_lunch_questions as question on question.household_id = member.household_id
    where question.id = new.question_id and member.user_id = new.reported_by and member.role = 'priya';
    return new;
end
$$;

revoke execute on function public.lifeanchor_set_reply_source() from public, authenticated, anon;

create trigger lifeanchor_set_reply_source
before insert on public.lifeanchor_lunch_replies
for each row execute function public.lifeanchor_set_reply_source();

commit;
