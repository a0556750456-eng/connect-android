drop policy if exists "Users register their own push devices" on public.push_devices;
create policy "Users register their own push devices"
  on public.push_devices for insert to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists "Users remove their own push devices" on public.push_devices;
create policy "Users remove their own push devices"
  on public.push_devices for delete to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists "Users update their own push devices" on public.push_devices;
create policy "Users update their own push devices"
  on public.push_devices for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

drop policy if exists "Users view their own push devices" on public.push_devices;
create policy "Users view their own push devices"
  on public.push_devices for select to authenticated
  using ((select auth.uid()) = user_id);

create or replace function public.create_direct_conversation(p_other_user_id uuid)
returns uuid
language sql
security invoker
set search_path = ''
as $$
  select private.create_direct_conversation(p_other_user_id);
$$;

revoke all on function public.create_direct_conversation(uuid) from public, anon;
grant execute on function public.create_direct_conversation(uuid) to authenticated;
