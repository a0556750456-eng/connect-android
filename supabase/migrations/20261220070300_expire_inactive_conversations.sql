create or replace function public.cleanup_stale_conversations(
  p_cutoff timestamptz,
  p_dry_run boolean default false
)
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
  affected integer := 0;
begin
  if p_dry_run then
    select count(*)::integer into affected
    from public.conversations c
    where c.created_at < p_cutoff
      and not exists (
        select 1 from public.messages m
        where m.conversation_id = c.id
          and m.created_at >= p_cutoff
      );
  else
    delete from public.conversations c
    where c.created_at < p_cutoff
      and not exists (
        select 1 from public.messages m
        where m.conversation_id = c.id
          and m.created_at >= p_cutoff
      );
    get diagnostics affected = row_count;
  end if;
  return affected;
end;
$$;

revoke all on function public.cleanup_stale_conversations(timestamptz, boolean) from public, anon, authenticated;
grant execute on function public.cleanup_stale_conversations(timestamptz, boolean) to service_role;
