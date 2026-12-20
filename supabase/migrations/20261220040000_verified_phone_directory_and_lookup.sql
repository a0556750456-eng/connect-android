-- Private index of verified phone numbers. Phone numbers are never exposed through profile queries.
create table if not exists public.verified_phone_directory (
    user_id uuid primary key references auth.users(id) on delete cascade,
    phone_e164 text not null unique,
    verified_at timestamptz not null default now()
);

alter table public.verified_phone_directory enable row level security;
revoke all on public.verified_phone_directory from anon, authenticated;

create or replace function public.sync_verified_phone_directory()
returns trigger
language plpgsql
security definer
set search_path = public, auth, pg_temp
as $$
begin
    if new.phone is not null and new.phone_confirmed_at is not null then
        insert into public.verified_phone_directory(user_id, phone_e164, verified_at)
        values (new.id, new.phone, new.phone_confirmed_at)
        on conflict (user_id) do update
        set phone_e164 = excluded.phone_e164,
            verified_at = excluded.verified_at;
    else
        delete from public.verified_phone_directory where user_id = new.id;
    end if;
    return new;
end;
$$;

drop trigger if exists sync_verified_phone_directory_trigger on auth.users;
create trigger sync_verified_phone_directory_trigger
after insert or update of phone, phone_confirmed_at on auth.users
for each row execute function public.sync_verified_phone_directory();

insert into public.verified_phone_directory(user_id, phone_e164, verified_at)
select id, phone, phone_confirmed_at
from auth.users
where phone is not null and phone_confirmed_at is not null
on conflict (user_id) do update
set phone_e164 = excluded.phone_e164,
    verified_at = excluded.verified_at;

create or replace function public.find_profile_by_verified_phone(p_phone text)
returns table (
    id uuid,
    username text,
    display_name text,
    bio text,
    avatar_path text
)
language plpgsql
stable
security definer
set search_path = public, pg_temp
as $$
begin
    if auth.uid() is null then
        raise exception 'Authentication required';
    end if;
    if p_phone is null or p_phone !~ '^\\+[1-9][0-9]{7,14}$' then
        raise exception 'Phone number must be in E.164 format';
    end if;

    return query
    select p.id, p.username, p.display_name, p.bio, p.avatar_path
    from public.verified_phone_directory d
    join public.profiles p on p.id = d.user_id
    where d.phone_e164 = p_phone
      and d.user_id <> auth.uid()
    limit 1;
end;
$$;

revoke all on function public.find_profile_by_verified_phone(text) from public, anon;
grant execute on function public.find_profile_by_verified_phone(text) to authenticated;
