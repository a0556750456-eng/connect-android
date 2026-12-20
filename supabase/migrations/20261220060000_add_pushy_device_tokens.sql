-- Pushy tokens coexist with FCM during the migration period.
alter table public.push_devices
  alter column fcm_token drop not null;

alter table public.push_devices
  add column if not exists pushy_token text;

create unique index if not exists push_devices_pushy_token_key
  on public.push_devices (pushy_token)
  where pushy_token is not null;
