create index if not exists call_signals_sender_created_idx on public.call_signals (sender_id, created_at desc);
