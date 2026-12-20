-- Fetch the user's conversation inbox in one request instead of N+1 PostgREST calls.
create index if not exists idx_messages_conversation_created_sender_cover
    on public.messages (conversation_id, created_at desc) include (sender_id);

create or replace function public.get_my_conversation_summaries()
returns table (
    conversation_id uuid,
    display_name text,
    username text,
    last_message text,
    last_message_at timestamptz,
    unread_count bigint,
    kind text
)
language sql
stable
security invoker
set search_path = ''
as $$
    select
        c.id as conversation_id,
        case
            when c.kind = 'group' then coalesce(nullif(c.title, ''), 'קבוצה')
            else coalesce(nullif(other_profile.display_name, ''), 'משתמש Connect')
        end as display_name,
        case when c.kind = 'direct' then other_profile.username else null end as username,
        coalesce(latest.body, 'עדיין אין הודעות') as last_message,
        latest.created_at as last_message_at,
        coalesce(unread.total, 0)::bigint as unread_count,
        c.kind
    from public.conversation_members cm
    join public.conversations c on c.id = cm.conversation_id
    left join lateral (
        select p.display_name, p.username
        from public.conversation_members other_member
        join public.profiles p on p.id = other_member.user_id
        where other_member.conversation_id = c.id
          and other_member.user_id <> auth.uid()
        limit 1
    ) other_profile on c.kind = 'direct'
    left join lateral (
        select m.body, m.created_at
        from public.messages m
        where m.conversation_id = c.id
          and m.created_at >= pg_catalog.now() - interval '48 hours'
        order by m.created_at desc
        limit 1
    ) latest on true
    left join lateral (
        select count(*) as total
        from public.messages m
        where m.conversation_id = c.id
          and m.sender_id <> auth.uid()
          and m.created_at >= pg_catalog.now() - interval '48 hours'
          and (cm.last_read_at is null or m.created_at > cm.last_read_at)
    ) unread on true
    where cm.user_id = auth.uid()
    order by latest.created_at desc nulls last
    limit 200;
$$;

revoke all on function public.get_my_conversation_summaries() from public, anon;
grant execute on function public.get_my_conversation_summaries() to authenticated;
