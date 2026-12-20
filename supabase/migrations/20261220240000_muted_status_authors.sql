-- Per-user status mute list. Muting hides another person's statuses only for the owner.
create table if not exists public.muted_status_authors (
    owner_id uuid not null references auth.users(id) on delete cascade,
    muted_user_id uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (owner_id, muted_user_id),
    constraint muted_status_authors_no_self check (owner_id <> muted_user_id)
);

create index if not exists muted_status_authors_muted_user_idx
    on public.muted_status_authors (muted_user_id);

alter table public.muted_status_authors enable row level security;

drop policy if exists "Users read their own muted status authors" on public.muted_status_authors;
create policy "Users read their own muted status authors"
    on public.muted_status_authors for select to authenticated
    using (owner_id = (select auth.uid()));

drop policy if exists "Users mute status authors for themselves" on public.muted_status_authors;
create policy "Users mute status authors for themselves"
    on public.muted_status_authors for insert to authenticated
    with check (
        owner_id = (select auth.uid())
        and muted_user_id <> (select auth.uid())
    );

drop policy if exists "Users unmute status authors for themselves" on public.muted_status_authors;
create policy "Users unmute status authors for themselves"
    on public.muted_status_authors for delete to authenticated
    using (owner_id = (select auth.uid()));
