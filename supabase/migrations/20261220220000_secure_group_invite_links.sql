-- Secure, revocable group invite links. Only a hash of the secret token is stored.
create table if not exists private.group_invites (
    id uuid primary key default pg_catalog.gen_random_uuid(),
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    token_hash bytea not null unique,
    created_by uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default pg_catalog.now(),
    expires_at timestamptz not null,
    max_uses integer not null check (max_uses between 1 and 50),
    uses_count integer not null default 0 check (uses_count >= 0),
    revoked_at timestamptz
);

alter table private.group_invites enable row level security;
revoke all on table private.group_invites from public, anon, authenticated;

create index if not exists group_invites_conversation_active_idx
    on private.group_invites(conversation_id, expires_at)
    where revoked_at is null;

create or replace function private.create_group_invite_internal(
    p_conversation_id uuid,
    p_expires_in_hours integer,
    p_max_uses integer
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_role text;
    v_token text;
    v_expires_at timestamptz;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;

    select m.member_role into v_role
      from public.conversation_members m
      join public.conversations c on c.id = m.conversation_id
     where m.conversation_id = p_conversation_id
       and m.user_id = v_uid
       and c.kind = 'group'
     for update of c;

    if coalesce(v_role, '') not in ('owner', 'admin') then
        raise exception 'רק בעלים או מנהלי קבוצה יכולים ליצור קישור הזמנה';
    end if;
    if p_expires_in_hours is null or p_expires_in_hours not between 1 and 720 then
        raise exception 'תוקף הקישור חייב להיות בין שעה ל־30 ימים';
    end if;
    if p_max_uses is null or p_max_uses not between 1 and 50 then
        raise exception 'אפשר להגדיר בין 1 ל־50 הצטרפויות';
    end if;

    v_token := pg_catalog.encode(extensions.gen_random_bytes(32), 'hex');
    if (
        select pg_catalog.count(*)
          from private.group_invites i
         where i.conversation_id = p_conversation_id
           and i.revoked_at is null
           and i.expires_at > pg_catalog.now()
           and i.uses_count < i.max_uses
    ) >= 5 then
        raise exception 'אפשר להחזיק עד 5 קישורי הזמנה פעילים לקבוצה';
    end if;

    v_expires_at := pg_catalog.now() + pg_catalog.make_interval(hours => p_expires_in_hours);

    insert into private.group_invites(conversation_id, token_hash, created_by, expires_at, max_uses)
    values (
        p_conversation_id,
        extensions.digest(pg_catalog.convert_to(v_token, 'UTF8'), 'sha256'),
        v_uid,
        v_expires_at,
        p_max_uses
    );

    return pg_catalog.jsonb_build_object(
        'token', v_token,
        'expires_at', v_expires_at,
        'max_uses', p_max_uses
    );
end;
$$;

create or replace function private.list_group_invites_internal(p_conversation_id uuid)
returns table (
    id uuid,
    created_at timestamptz,
    expires_at timestamptz,
    max_uses integer,
    uses_count integer,
    revoked_at timestamptz
)
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_role text;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;

    select m.member_role into v_role
      from public.conversation_members m
      join public.conversations c on c.id = m.conversation_id
     where m.conversation_id = p_conversation_id
       and m.user_id = v_uid
       and c.kind = 'group';

    if coalesce(v_role, '') not in ('owner', 'admin') then
        raise exception 'אין הרשאה לצפות בקישורי ההזמנה';
    end if;

    return query
    select i.id, i.created_at, i.expires_at, i.max_uses, i.uses_count, i.revoked_at
      from private.group_invites i
     where i.conversation_id = p_conversation_id
       and i.revoked_at is null
       and i.expires_at > pg_catalog.now()
       and i.uses_count < i.max_uses
     order by i.created_at desc
     limit 20;
end;
$$;

create or replace function private.revoke_group_invite_internal(p_invite_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_conversation_id uuid;
    v_role text;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;

    select conversation_id into v_conversation_id
      from private.group_invites
     where id = p_invite_id and revoked_at is null;

    if v_conversation_id is null then raise exception 'קישור ההזמנה לא נמצא או כבר בוטל'; end if;

    select m.member_role into v_role
      from public.conversation_members m
      join public.conversations c on c.id = m.conversation_id
     where m.conversation_id = v_conversation_id
       and m.user_id = v_uid
       and c.kind = 'group';

    if coalesce(v_role, '') not in ('owner', 'admin') then
        raise exception 'רק בעלים או מנהלי קבוצה יכולים לבטל קישור';
    end if;

    update private.group_invites
       set revoked_at = pg_catalog.now()
     where id = p_invite_id and revoked_at is null;
end;
$$;

create or replace function private.join_group_by_invite_internal(p_token text)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := auth.uid();
    v_invite private.group_invites%rowtype;
    v_kind text;
    v_member_count integer;
begin
    if v_uid is null then raise exception 'נדרשת התחברות לחשבון'; end if;
    if p_token is null or p_token !~ '^[a-fA-F0-9]{64}$' then
        raise exception 'קישור ההזמנה אינו תקין';
    end if;

    select * into v_invite
      from private.group_invites i
     where i.token_hash = extensions.digest(pg_catalog.convert_to(pg_catalog.lower(p_token), 'UTF8'), 'sha256')
     for update;

    if v_invite.id is null then raise exception 'קישור ההזמנה לא נמצא'; end if;
    if v_invite.revoked_at is not null then raise exception 'קישור ההזמנה בוטל'; end if;
    if v_invite.expires_at <= pg_catalog.now() then raise exception 'תוקף קישור ההזמנה פג'; end if;

    -- Serialize joins for this group so simultaneous invite links cannot exceed its 50-member cap.
    select c.kind into v_kind
      from public.conversations c
     where c.id = v_invite.conversation_id
     for update;
    if v_kind is distinct from 'group' then raise exception 'הקבוצה אינה זמינה'; end if;

    if exists (
        select 1 from public.conversation_members m
         where m.conversation_id = v_invite.conversation_id and m.user_id = v_uid
    ) then
        return v_invite.conversation_id;
    end if;

    if v_invite.uses_count >= v_invite.max_uses then
        raise exception 'קישור ההזמנה הגיע למספר ההצטרפויות המרבי';
    end if;

    select pg_catalog.count(*) into v_member_count
      from public.conversation_members m
     where m.conversation_id = v_invite.conversation_id;
    if v_member_count >= 50 then raise exception 'הקבוצה מלאה'; end if;

    insert into public.conversation_members(conversation_id, user_id, member_role, joined_at)
    values (v_invite.conversation_id, v_uid, 'member', pg_catalog.now());

    update private.group_invites
       set uses_count = uses_count + 1
     where id = v_invite.id;

    return v_invite.conversation_id;
end;
$$;

revoke all on function private.create_group_invite_internal(uuid, integer, integer) from public, anon;
revoke all on function private.list_group_invites_internal(uuid) from public, anon;
revoke all on function private.revoke_group_invite_internal(uuid) from public, anon;
revoke all on function private.join_group_by_invite_internal(text) from public, anon;

grant usage on schema private to authenticated;
grant execute on function private.create_group_invite_internal(uuid, integer, integer) to authenticated;
grant execute on function private.list_group_invites_internal(uuid) to authenticated;
grant execute on function private.revoke_group_invite_internal(uuid) to authenticated;
grant execute on function private.join_group_by_invite_internal(text) to authenticated;

create or replace function public.create_group_invite(
    p_conversation_id uuid, p_expires_in_hours integer default 168, p_max_uses integer default 20
) returns jsonb
language sql security invoker set search_path = ''
as $$ select private.create_group_invite_internal(p_conversation_id, p_expires_in_hours, p_max_uses); $$;

create or replace function public.list_group_invites(p_conversation_id uuid)
returns table (id uuid, created_at timestamptz, expires_at timestamptz, max_uses integer, uses_count integer, revoked_at timestamptz)
language sql security invoker set search_path = ''
as $$ select * from private.list_group_invites_internal(p_conversation_id); $$;

create or replace function public.revoke_group_invite(p_invite_id uuid)
returns void
language sql security invoker set search_path = ''
as $$ select private.revoke_group_invite_internal(p_invite_id); $$;

create or replace function public.join_group_by_invite(p_token text)
returns uuid
language sql security invoker set search_path = ''
as $$ select private.join_group_by_invite_internal(p_token); $$;

revoke all on function public.create_group_invite(uuid, integer, integer) from public, anon;
revoke all on function public.list_group_invites(uuid) from public, anon;
revoke all on function public.revoke_group_invite(uuid) from public, anon;
revoke all on function public.join_group_by_invite(text) from public, anon;
grant execute on function public.create_group_invite(uuid, integer, integer) to authenticated;
grant execute on function public.list_group_invites(uuid) to authenticated;
grant execute on function public.revoke_group_invite(uuid) to authenticated;
grant execute on function public.join_group_by_invite(text) to authenticated;
