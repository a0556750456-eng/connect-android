create extension if not exists pg_cron with schema pg_catalog;

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create table if not exists private.retention_config (
  id integer primary key default 1 check (id = 1),
  secret_hash bytea not null,
  updated_at timestamptz not null default now()
);

create or replace function public.verify_retention_key(p_key text)
returns boolean
language sql
security definer
set search_path = ''
as $$
  select exists (
    select 1 from private.retention_config c
    where c.id = 1
      and c.secret_hash = extensions.digest(convert_to(p_key, 'UTF8'), 'sha256')
  );
$$;

revoke all on function public.verify_retention_key(text) from public, anon, authenticated;
grant execute on function public.verify_retention_key(text) to service_role;
