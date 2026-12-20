-- Enforce case-insensitive unique usernames.
-- Null and blank usernames remain valid for accounts that have not chosen one.
create unique index if not exists profiles_username_ci_unique
on public.profiles (lower(btrim(username)))
where username is not null and btrim(username) <> '';
