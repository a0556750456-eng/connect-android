-- Secure group administration RPCs.
create or replace function private.update_group_details_internal(
    p_conversation_id uuid, p_title text, p_description text
) returns void
language plpgsql security definer set search_path = ''
as $$
declare v_uid uuid := auth.uid(); v_role text;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    select m.member_role into v_role
      from public.conversation_members m
      join public.conversations c on c.id = m.conversation_id
     where m.conversation_id = p_conversation_id and m.user_id = v_uid and c.kind = 'group';
    if v_role not in ('owner','admin') then raise exception 'אין הרשאה לשנות את פרטי הקבוצה'; end if;
    if pg_catalog.length(pg_catalog.btrim(coalesce(p_title,''))) not between 1 and 60 then
        raise exception 'שם הקבוצה חייב להכיל 1 עד 60 תווים';
    end if;
    if pg_catalog.length(pg_catalog.btrim(coalesce(p_description,''))) > 250 then
        raise exception 'תיאור הקבוצה ארוך מדי';
    end if;
    update public.conversations
       set title = pg_catalog.btrim(p_title), description = pg_catalog.btrim(coalesce(p_description,''))
     where id = p_conversation_id and kind = 'group';
end; $$;

create or replace function private.add_group_members_internal(
    p_conversation_id uuid, p_member_ids uuid[]
) returns integer
language plpgsql security definer set search_path = ''
as $$
declare v_uid uuid := auth.uid(); v_role text; v_count integer; v_added integer;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    select m.member_role into v_role
      from public.conversation_members m join public.conversations c on c.id=m.conversation_id
     where m.conversation_id=p_conversation_id and m.user_id=v_uid and c.kind='group';
    if v_role not in ('owner','admin') then raise exception 'רק מנהלים יכולים לצרף משתתפים'; end if;
    if coalesce(pg_catalog.cardinality(p_member_ids),0) < 1 or pg_catalog.cardinality(p_member_ids)>49 then
        raise exception 'יש לבחור בין איש קשר אחד ל־49 אנשי קשר';
    end if;
    if exists(select 1 from pg_catalog.unnest(p_member_ids) x group by x having pg_catalog.count(*)>1) then
        raise exception 'נבחרו אנשי קשר כפולים';
    end if;
    if exists(
        select 1 from pg_catalog.unnest(p_member_ids) x(user_id)
         where x.user_id is null or x.user_id=v_uid
            or not exists(select 1 from public.contact_links l where l.owner_id=v_uid and l.contact_id=x.user_id)
    ) then raise exception 'אפשר לצרף רק אנשי קשר שמורים'; end if;
    select pg_catalog.count(*) into v_count from public.conversation_members where conversation_id=p_conversation_id;
    if v_count + (select pg_catalog.count(*) from pg_catalog.unnest(p_member_ids) x(user_id)
                   where not exists(select 1 from public.conversation_members m where m.conversation_id=p_conversation_id and m.user_id=x.user_id)) > 50 then
        raise exception 'הקבוצה יכולה להכיל עד 50 משתתפים';
    end if;
    insert into public.conversation_members(conversation_id,user_id,member_role,joined_at)
    select p_conversation_id,x.user_id,'member',pg_catalog.now()
      from pg_catalog.unnest(p_member_ids) x(user_id)
     where not exists(select 1 from public.conversation_members m where m.conversation_id=p_conversation_id and m.user_id=x.user_id);
    get diagnostics v_added = row_count;
    return v_added;
end; $$;

create or replace function private.remove_group_member_internal(
    p_conversation_id uuid, p_user_id uuid
) returns void
language plpgsql security definer set search_path = ''
as $$
declare v_uid uuid := auth.uid(); v_actor_role text; v_target_role text;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    select m.member_role into v_actor_role from public.conversation_members m
      join public.conversations c on c.id=m.conversation_id
     where m.conversation_id=p_conversation_id and m.user_id=v_uid and c.kind='group';
    select member_role into v_target_role from public.conversation_members
     where conversation_id=p_conversation_id and user_id=p_user_id;
    if v_target_role is null then raise exception 'המשתתף לא נמצא בקבוצה'; end if;
    if p_user_id = v_uid then
        if v_target_role='owner' then raise exception 'בעל הקבוצה צריך להעביר בעלות לפני יציאה'; end if;
    elsif v_actor_role='owner' then
        if v_target_role='owner' then raise exception 'אי אפשר להסיר את בעל הקבוצה'; end if;
    elsif v_actor_role='admin' then
        if v_target_role <> 'member' then raise exception 'מנהל יכול להסיר משתתפים רגילים בלבד'; end if;
    else
        raise exception 'אין הרשאה להסיר משתתף';
    end if;
    delete from public.conversation_members where conversation_id=p_conversation_id and user_id=p_user_id;
end; $$;

create or replace function private.set_group_member_role_internal(
    p_conversation_id uuid, p_user_id uuid, p_role text
) returns void
language plpgsql security definer set search_path = ''
as $$
declare v_uid uuid := auth.uid();
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    if p_role not in ('admin','member') then raise exception 'תפקיד לא תקין'; end if;
    if not exists(select 1 from public.conversation_members m join public.conversations c on c.id=m.conversation_id
                   where m.conversation_id=p_conversation_id and m.user_id=v_uid and m.member_role='owner' and c.kind='group') then
        raise exception 'רק בעל הקבוצה יכול לשנות תפקידי מנהלים';
    end if;
    if not exists(select 1 from public.conversation_members where conversation_id=p_conversation_id and user_id=p_user_id and member_role <> 'owner') then
        raise exception 'לא ניתן לשנות את תפקיד בעל הקבוצה או משתמש שאינו חבר';
    end if;
    update public.conversation_members set member_role=p_role
     where conversation_id=p_conversation_id and user_id=p_user_id;
end; $$;

revoke all on function private.update_group_details_internal(uuid,text,text) from public,anon;
revoke all on function private.add_group_members_internal(uuid,uuid[]) from public,anon;
revoke all on function private.remove_group_member_internal(uuid,uuid) from public,anon;
revoke all on function private.set_group_member_role_internal(uuid,uuid,text) from public,anon;
grant usage on schema private to authenticated;
grant execute on function private.update_group_details_internal(uuid,text,text) to authenticated;
grant execute on function private.add_group_members_internal(uuid,uuid[]) to authenticated;
grant execute on function private.remove_group_member_internal(uuid,uuid) to authenticated;
grant execute on function private.set_group_member_role_internal(uuid,uuid,text) to authenticated;

create or replace function public.update_group_details(p_conversation_id uuid,p_title text,p_description text default '')
returns void language sql security invoker set search_path = ''
as $$ select private.update_group_details_internal(p_conversation_id,p_title,p_description); $$;
create or replace function public.add_group_members(p_conversation_id uuid,p_member_ids uuid[])
returns integer language sql security invoker set search_path = ''
as $$ select private.add_group_members_internal(p_conversation_id,p_member_ids); $$;
create or replace function public.remove_group_member(p_conversation_id uuid,p_user_id uuid)
returns void language sql security invoker set search_path = ''
as $$ select private.remove_group_member_internal(p_conversation_id,p_user_id); $$;
create or replace function public.set_group_member_role(p_conversation_id uuid,p_user_id uuid,p_role text)
returns void language sql security invoker set search_path = ''
as $$ select private.set_group_member_role_internal(p_conversation_id,p_user_id,p_role); $$;

revoke all on function public.update_group_details(uuid,text,text) from public,anon;
revoke all on function public.add_group_members(uuid,uuid[]) from public,anon;
revoke all on function public.remove_group_member(uuid,uuid) from public,anon;
revoke all on function public.set_group_member_role(uuid,uuid,text) from public,anon;
grant execute on function public.update_group_details(uuid,text,text) to authenticated;
grant execute on function public.add_group_members(uuid,uuid[]) to authenticated;
grant execute on function public.remove_group_member(uuid,uuid) to authenticated;
grant execute on function public.set_group_member_role(uuid,uuid,text) to authenticated;
