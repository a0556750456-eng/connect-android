revoke all privileges on table public.call_sessions from authenticated;
revoke update (status, answered_at, ended_at) on table public.call_sessions from authenticated;
grant select, insert on table public.call_sessions to authenticated;
grant update (status, answered_at, ended_at) on table public.call_sessions to authenticated;

revoke all privileges on table public.call_signals from authenticated;
grant select, insert on table public.call_signals to authenticated;
