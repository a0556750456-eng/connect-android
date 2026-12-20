create table if not exists public.contact_links (
    owner_id uuid not null references auth.users(id) on delete cascade,
    contact_id uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default now(),
    constraint contact_links_pkey primary key (owner_id, contact_id),
    constraint contact_links_not_self check (owner_id <> contact_id)
);

alter table public.contact_links enable row level security;
grant select, insert, delete on public.contact_links to authenticated;

create policy "Users read their own contacts"
    on public.contact_links for select to authenticated
    using ((select auth.uid()) = owner_id);

create policy "Users add their own contacts"
    on public.contact_links for insert to authenticated
    with check ((select auth.uid()) = owner_id and owner_id <> contact_id);

create policy "Users remove their own contacts"
    on public.contact_links for delete to authenticated
    using ((select auth.uid()) = owner_id);

create index if not exists contact_links_contact_id_idx
    on public.contact_links(contact_id);
