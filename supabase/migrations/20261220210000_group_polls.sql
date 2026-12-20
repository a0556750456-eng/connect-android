create table if not exists public.group_polls (
    message_id uuid primary key references public.messages(id) on delete cascade,
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    created_by uuid not null references auth.users(id) on delete cascade,
    options jsonb not null,
    is_closed boolean not null default false,
    created_at timestamptz not null default now(),
    constraint group_polls_options_array check (jsonb_typeof(options) = 'array')
);

create index if not exists group_polls_conversation_created_idx
    on public.group_polls(conversation_id, created_at desc);

create table if not exists public.group_poll_votes (
    message_id uuid not null references public.group_polls(message_id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    option_index integer not null check (option_index >= 0),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    primary key (message_id, user_id)
);

create index if not exists group_poll_votes_message_option_idx
    on public.group_poll_votes(message_id, option_index);

alter table public.group_polls enable row level security;
alter table public.group_poll_votes enable row level security;

drop policy if exists "Group members read polls" on public.group_polls;
create policy "Group members read polls" on public.group_polls
for select to authenticated
using (private.is_conversation_member(conversation_id));

drop policy if exists "Group members read poll votes" on public.group_poll_votes;
create policy "Group members read poll votes" on public.group_poll_votes
for select to authenticated
using (
    exists (
        select 1 from public.group_polls p
        where p.message_id = group_poll_votes.message_id
          and private.is_conversation_member(p.conversation_id)
    )
);

revoke all on public.group_polls from anon, authenticated;
revoke all on public.group_poll_votes from anon, authenticated;
grant select on public.group_polls to authenticated;
grant select on public.group_poll_votes to authenticated;

create or replace function private.create_group_poll_internal(
    p_conversation_id uuid,
    p_question text,
    p_options jsonb
) returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_question text := pg_catalog.btrim(coalesce(p_question, ''));
    v_message_id uuid;
    v_option_count integer;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    if not private.is_conversation_member(p_conversation_id) then raise exception 'רק משתתפי הקבוצה יכולים ליצור סקר'; end if;
    if not exists(select 1 from public.conversations c where c.id=p_conversation_id and c.kind='group') then
        raise exception 'אפשר ליצור סקר רק בקבוצה';
    end if;
    if pg_catalog.length(v_question) not between 1 and 180 then raise exception 'השאלה חייבת להכיל 1 עד 180 תווים'; end if;
    if pg_catalog.jsonb_typeof(p_options) <> 'array' then raise exception 'אפשרויות הסקר אינן תקינות'; end if;
    v_option_count := pg_catalog.jsonb_array_length(p_options);
    if v_option_count < 2 or v_option_count > 8 then raise exception 'בסקר חייבות להיות 2 עד 8 אפשרויות'; end if;
    if exists (
        select 1 from pg_catalog.jsonb_array_elements(p_options) as item(value)
        where pg_catalog.jsonb_typeof(item.value) <> 'string'
           or pg_catalog.length(pg_catalog.btrim(item.value #>> '{}')) not between 1 and 60
    ) then raise exception 'כל אפשרות חייבת להכיל 1 עד 60 תווים'; end if;
    if (select pg_catalog.count(distinct pg_catalog.lower(pg_catalog.btrim(item.value #>> '{}')))
        from pg_catalog.jsonb_array_elements(p_options) as item(value)) <> v_option_count then
        raise exception 'אין להוסיף אפשרויות כפולות';
    end if;

    insert into public.messages(conversation_id, sender_id, body, message_type)
    values (p_conversation_id, v_uid, v_question, 'poll')
    returning id into v_message_id;

    insert into public.group_polls(message_id, conversation_id, created_by, options)
    values (v_message_id, p_conversation_id, v_uid, p_options);
    return v_message_id;
end;
$$;

create or replace function private.cast_group_poll_vote_internal(
    p_message_id uuid,
    p_option_index integer
) returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_conversation_id uuid;
    v_options jsonb;
    v_is_closed boolean;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    select p.conversation_id, p.options, p.is_closed
      into v_conversation_id, v_options, v_is_closed
      from public.group_polls p where p.message_id=p_message_id;
    if v_conversation_id is null then raise exception 'הסקר לא נמצא'; end if;
    if not private.is_conversation_member(v_conversation_id) then raise exception 'רק משתתפי הקבוצה יכולים להצביע'; end if;
    if v_is_closed then raise exception 'הסקר נסגר להצבעה'; end if;
    if p_option_index is null or p_option_index < 0 or p_option_index >= pg_catalog.jsonb_array_length(v_options) then
        raise exception 'אפשרות ההצבעה אינה תקינה';
    end if;
    insert into public.group_poll_votes(message_id, user_id, option_index, created_at, updated_at)
    values (p_message_id, v_uid, p_option_index, pg_catalog.now(), pg_catalog.now())
    on conflict (message_id, user_id)
    do update set option_index=excluded.option_index, updated_at=pg_catalog.now();
end;
$$;

create or replace function private.close_group_poll_internal(p_message_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_creator uuid;
    v_conversation_id uuid;
    v_role text;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    select p.created_by, p.conversation_id into v_creator, v_conversation_id
      from public.group_polls p where p.message_id=p_message_id;
    if v_conversation_id is null then raise exception 'הסקר לא נמצא'; end if;
    select m.member_role into v_role from public.conversation_members m
      where m.conversation_id=v_conversation_id and m.user_id=v_uid;
    if v_uid <> v_creator and coalesce(v_role,'') not in ('owner','admin') then
        raise exception 'רק יוצר הסקר או מנהלי הקבוצה יכולים לסגור אותו';
    end if;
    update public.group_polls set is_closed=true where message_id=p_message_id;
end;
$$;

revoke all on function private.create_group_poll_internal(uuid,text,jsonb) from public, anon;
revoke all on function private.cast_group_poll_vote_internal(uuid,integer) from public, anon;
revoke all on function private.close_group_poll_internal(uuid) from public, anon;
grant usage on schema private to authenticated;
grant execute on function private.create_group_poll_internal(uuid,text,jsonb) to authenticated;
grant execute on function private.cast_group_poll_vote_internal(uuid,integer) to authenticated;
grant execute on function private.close_group_poll_internal(uuid) to authenticated;

create or replace function public.create_group_poll(p_conversation_id uuid,p_question text,p_options jsonb)
returns uuid language sql security invoker set search_path=''
as $$ select private.create_group_poll_internal(p_conversation_id,p_question,p_options); $$;
create or replace function public.cast_group_poll_vote(p_message_id uuid,p_option_index integer)
returns void language sql security invoker set search_path=''
as $$ select private.cast_group_poll_vote_internal(p_message_id,p_option_index); $$;
create or replace function public.close_group_poll(p_message_id uuid)
returns void language sql security invoker set search_path=''
as $$ select private.close_group_poll_internal(p_message_id); $$;

revoke all on function public.create_group_poll(uuid,text,jsonb) from public, anon;
revoke all on function public.cast_group_poll_vote(uuid,integer) from public, anon;
revoke all on function public.close_group_poll(uuid) from public, anon;
grant execute on function public.create_group_poll(uuid,text,jsonb) to authenticated;
grant execute on function public.cast_group_poll_vote(uuid,integer) to authenticated;
grant execute on function public.close_group_poll(uuid) to authenticated;

do $$
begin
    if not exists(select 1 from pg_catalog.pg_publication_tables where pubname='supabase_realtime' and schemaname='public' and tablename='group_poll_votes') then
        alter publication supabase_realtime add table public.group_poll_votes;
    end if;
end $$;
