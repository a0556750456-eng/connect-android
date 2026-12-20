-- Aggregate every poll and its vote counts in one request for group chats.
create or replace function public.get_group_poll_summaries(p_conversation_id uuid)
returns table (
    message_id uuid,
    created_by uuid,
    options jsonb,
    is_closed boolean,
    vote_counts integer[],
    my_option_index integer
)
language sql
stable
security invoker
set search_path = ''
as $$
    select
        p.message_id,
        p.created_by,
        p.options,
        p.is_closed,
        array(
            select (
                select count(*)::integer
                from public.group_poll_votes v
                where v.message_id = p.message_id
                  and v.option_index = option.option_index
            )
            from pg_catalog.generate_series(0, pg_catalog.jsonb_array_length(p.options) - 1) as option(option_index)
        ) as vote_counts,
        (
            select v.option_index
            from public.group_poll_votes v
            where v.message_id = p.message_id
              and v.user_id = auth.uid()
            limit 1
        ) as my_option_index
    from public.group_polls p
    join public.conversations c on c.id = p.conversation_id
    where p.conversation_id = p_conversation_id
      and c.kind = 'group'
      and exists (
          select 1
          from public.conversation_members cm
          where cm.conversation_id = p_conversation_id
            and cm.user_id = auth.uid()
      )
    order by p.created_at asc
    limit 100;
$$;

revoke all on function public.get_group_poll_summaries(uuid) from public, anon;
grant execute on function public.get_group_poll_summaries(uuid) to authenticated;
