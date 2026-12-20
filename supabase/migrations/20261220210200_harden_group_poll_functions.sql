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
    if coalesce(pg_catalog.jsonb_typeof(p_options), '') <> 'array' then raise exception 'אפשרויות הסקר אינן תקינות'; end if;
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
    if not private.is_conversation_member(v_conversation_id) then raise exception 'רק משתתפי הקבוצה יכולים לסגור סקר'; end if;
    select m.member_role into v_role from public.conversation_members m
      where m.conversation_id=v_conversation_id and m.user_id=v_uid;
    if v_uid <> v_creator and coalesce(v_role,'') not in ('owner','admin') then
        raise exception 'רק יוצר הסקר או מנהלי הקבוצה יכולים לסגור אותו';
    end if;
    update public.group_polls set is_closed=true where message_id=p_message_id;
end;
$$;
