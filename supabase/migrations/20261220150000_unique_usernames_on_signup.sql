-- Enforce case-insensitive unique usernames and save the chosen username at signup.
-- Existing null usernames (including Google-created profiles) remain allowed until users choose one.
create unique index if not exists profiles_username_ci_unique
on public.profiles (lower(btrim(username)))
where username is not null and btrim(username) <> '';

create or replace function private.create_profile_for_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
  requested_username text;
begin
  requested_username := nullif(lower(btrim(new.raw_user_meta_data ->> 'username')), '');

  insert into public.profiles (id, display_name, username)
  values (
    new.id,
    coalesce(nullif(btrim(new.raw_user_meta_data ->> 'display_name'), ''), ''),
    requested_username
  )
  on conflict (id) do nothing;

  return new;
end;
$function$;
