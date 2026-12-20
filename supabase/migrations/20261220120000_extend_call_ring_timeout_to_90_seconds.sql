-- Give recipients more time to receive and answer an incoming call.
-- Keep this in sync with push-dispatch's 90-second delivery TTL.
alter table public.call_sessions
  alter column expires_at set default (now() + interval '90 seconds');
