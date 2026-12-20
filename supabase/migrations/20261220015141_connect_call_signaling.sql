create table if not exists public.call_sessions (
    id uuid primary key default gen_random_uuid(),
    caller_id uuid not null references auth.users(id) on delete cascade,
    callee_id uuid not null references auth.users(id) on delete cascade,
    media_type text not null check (media_type in ('audio', 'video')),
    status text not null default 'ringing'
        check (status in ('ringing', 'accepted', 'rejected', 'busy', 'cancelled', 'ended', 'missed')),
    created_at timestamptz not null default now(),
    answered_at timestamptz,
    ended_at timestamptz,
    expires_at timestamptz not null default (now() + interval '45 seconds'),
    constraint call_sessions_distinct_users check (caller_id <> callee_id)
);

create index if not exists call_sessions_caller_created_idx
    on public.call_sessions (caller_id, created_at desc);
create index if not exists call_sessions_callee_status_idx
    on public.call_sessions (callee_id, status, created_at desc);

alter table public.call_sessions enable row level security;
grant select, insert on public.call_sessions to authenticated;
grant update (status, answered_at, ended_at) on public.call_sessions to authenticated;

drop policy if exists "Call participants read their sessions" on public.call_sessions;
create policy "Call participants read their sessions"
    on public.call_sessions for select to authenticated
    using ((select auth.uid()) in (caller_id, callee_id));

drop policy if exists "Users start calls as themselves" on public.call_sessions;
create policy "Users start calls as themselves"
    on public.call_sessions for insert to authenticated
    with check (
        caller_id = (select auth.uid())
        and callee_id <> (select auth.uid())
    );

drop policy if exists "Call participants update call status" on public.call_sessions;
create policy "Call participants update call status"
    on public.call_sessions for update to authenticated
    using ((select auth.uid()) in (caller_id, callee_id))
    with check ((select auth.uid()) in (caller_id, callee_id));

create table if not exists public.call_signals (
    id uuid primary key default gen_random_uuid(),
    call_id uuid not null references public.call_sessions(id) on delete cascade,
    sender_id uuid not null references auth.users(id) on delete cascade,
    recipient_id uuid not null references auth.users(id) on delete cascade,
    signal_type text not null
        check (signal_type in ('offer', 'answer', 'ice_candidate', 'hangup', 'reject', 'busy')),
    payload jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now(),
    constraint call_signals_distinct_users check (sender_id <> recipient_id),
    constraint call_signals_payload_size check (pg_column_size(payload) <= 65536)
);

create index if not exists call_signals_call_created_idx
    on public.call_signals (call_id, created_at asc);
create index if not exists call_signals_recipient_created_idx
    on public.call_signals (recipient_id, created_at desc);

alter table public.call_signals enable row level security;
grant select, insert on public.call_signals to authenticated;

drop policy if exists "Call participants read signaling events" on public.call_signals;
create policy "Call participants read signaling events"
    on public.call_signals for select to authenticated
    using (
        (select auth.uid()) in (sender_id, recipient_id)
        and exists (
            select 1 from public.call_sessions s
            where s.id = call_signals.call_id
              and (select auth.uid()) in (s.caller_id, s.callee_id)
        )
    );

drop policy if exists "Only call participants send signaling events" on public.call_signals;
create policy "Only call participants send signaling events"
    on public.call_signals for insert to authenticated
    with check (
        sender_id = (select auth.uid())
        and exists (
            select 1 from public.call_sessions s
            where s.id = call_signals.call_id
              and (
                  (s.caller_id = (select auth.uid()) and s.callee_id = call_signals.recipient_id)
                  or
                  (s.callee_id = (select auth.uid()) and s.caller_id = call_signals.recipient_id)
              )
        )
    );

do $$
begin
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime'
          and schemaname = 'public'
          and tablename = 'call_sessions'
    ) then
        alter publication supabase_realtime add table public.call_sessions;
    end if;

    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime'
          and schemaname = 'public'
          and tablename = 'call_signals'
    ) then
        alter publication supabase_realtime add table public.call_signals;
    end if;
end
$$;
