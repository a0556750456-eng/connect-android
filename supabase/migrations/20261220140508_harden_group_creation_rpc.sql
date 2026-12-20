create or replace function private.create_group_conversation_internal(
    p_title text,
    p_description text,
    p_member_ids uuid[]
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_user_id uuid := auth.uid();
    v_title text := pg_catalog.btrim(coalesce(p_title, ''));
    v_description text := pg_catalog.btrim(coalesce(p_description, ''));
    v_member_ids uuid[] := coalesce(p_member_ids, '{}'::uuid[]);
    v_conversation_id uuid;
begin
    if v_user_id is null then
        raise exception 'נדרשת התחברות לחשבון';
    end if;
    if pg_catalog.length(v_title) < 1 or pg_catalog.length(v_title) > 60 then
        raise exception 'שם הקבוצה חייב להכיל 1 עד 60 תווים';
    end if;
    if pg_catalog.length(v_description) > 250 then
        raise exception 'תיאור הקבוצה יכול להכיל עד 250 תווים';
    end if;
    if pg_catalog.cardinality(v_member_ids) > 49 then
        raise exception 'אפשר לצרף עד 49 משתתפים לקבוצה';
    end if;
    if exists (
        select 1 from pg_catalog.unnest(v_member_ids) as supplied(user_id)
        group by supplied.user_id having pg_catalog.count(*) > 1
    ) then
        raise exception 'רשימת המשתתפים מכילה כפילות';
    end if;
    if exists (
        select 1
        from pg_catalog.unnest(v_member_ids) as supplied(user_id)
        where supplied.user_id is null
           or supplied.user_id = v_user_id
           or not exists (
               select 1 from public.contact_links link
               where link.owner_id = v_user_id
                 and link.contact_id = supplied.user_id
           )
    ) then
        raise exception 'אפשר להוסיף לקבוצה רק אנשי קשר שמורים';
    end if;

    insert into public.conversations (kind, title, description, created_by)
    values ('group', v_title, v_description, v_user_id)
    returning id into v_conversation_id;

    insert into public.conversation_members (conversation_id, user_id, member_role, joined_at)
    values (v_conversation_id, v_user_id, 'owner', pg_catalog.now());

    insert into public.conversation_members (conversation_id, user_id, member_role, joined_at)
    select v_conversation_id, supplied.user_id, 'member', pg_catalog.now()
    from pg_catalog.unnest(v_member_ids) as supplied(user_id);

    return v_conversation_id;
end;
$$;

revoke all on function private.create_group_conversation_internal(text, text, uuid[]) from public, anon;
grant usage on schema private to authenticated;
grant execute on function private.create_group_conversation_internal(text, text, uuid[]) to authenticated;

create or replace function public.create_group_conversation(
    p_title text,
    p_description text default '',
    p_member_ids uuid[] default '{}'::uuid[]
)
returns uuid
language sql
security invoker
set search_path = ''
as $$
    select private.create_group_conversation_internal(p_title, p_description, p_member_ids);
$$;

revoke all on function public.create_group_conversation(text, text, uuid[]) from public, anon;
grant execute on function public.create_group_conversation(text, text, uuid[]) to authenticated;
