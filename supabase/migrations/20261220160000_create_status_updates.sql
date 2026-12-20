-- Connect status updates: contacts-only visibility, 24-hour expiry, and view tracking.
create table if not exists public.status_updates (
    id uuid primary key default gen_random_uuid(),
    author_id uuid not null references auth.users(id) on delete cascade,
    text_content text not null default '',
    media_type text not null default 'text'
        check (media_type in ('text', 'image', 'video')),
    media_path text,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null default (now() + interval '24 hours'),
    constraint status_updates_content_check
        check (char_length(text_content) <= 700 and (char_length(text_content) > 0 or media_path is not null))
);

create index if not exists status_updates_author_expiry_idx
    on public.status_updates(author_id, expires_at desc);
create index if not exists status_updates_expiry_idx
    on public.status_updates(expires_at);

create table if not exists public.status_views (
    status_id uuid not null references public.status_updates(id) on delete cascade,
    viewer_id uuid not null references auth.users(id) on delete cascade,
    viewed_at timestamptz not null default now(),
    primary key (status_id, viewer_id)
);

create index if not exists status_views_viewer_idx
    on public.status_views(viewer_id, viewed_at desc);

alter table public.status_updates enable row level security;
alter table public.status_views enable row level security;

grant select, insert, delete on public.status_updates to authenticated;
grant select, insert on public.status_views to authenticated;

drop policy if exists "Status author and contacts can read active statuses" on public.status_updates;
create policy "Status author and contacts can read active statuses"
    on public.status_updates for select to authenticated
    using (
        expires_at > now()
        and (
            author_id = (select auth.uid())
            or exists (
                select 1 from public.contact_links c
                where c.owner_id = (select auth.uid())
                  and c.contact_id = status_updates.author_id
            )
        )
    );

drop policy if exists "Users create their own statuses" on public.status_updates;
create policy "Users create their own statuses"
    on public.status_updates for insert to authenticated
    with check (
        author_id = (select auth.uid())
        and expires_at > now()
        and expires_at <= now() + interval '24 hours 5 minutes'
    );

drop policy if exists "Users delete their own statuses" on public.status_updates;
create policy "Users delete their own statuses"
    on public.status_updates for delete to authenticated
    using (author_id = (select auth.uid()));

drop policy if exists "Viewers can read status views" on public.status_views;
create policy "Viewers can read status views"
    on public.status_views for select to authenticated
    using (
        viewer_id = (select auth.uid())
        or exists (
            select 1 from public.status_updates s
            where s.id = status_views.status_id
              and s.author_id = (select auth.uid())
        )
    );

drop policy if exists "Users mark statuses as viewed" on public.status_views;
create policy "Users mark statuses as viewed"
    on public.status_views for insert to authenticated
    with check (
        viewer_id = (select auth.uid())
        and exists (
            select 1 from public.status_updates s
            where s.id = status_views.status_id
              and s.expires_at > now()
              and (
                  s.author_id = (select auth.uid())
                  or exists (
                      select 1 from public.contact_links c
                      where c.owner_id = (select auth.uid())
                        and c.contact_id = s.author_id
                  )
              )
        )
    );

-- Private media bucket. Object reads are allowed only while an active,
-- visible status references the object; uploads are restricted to the user's folder.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('status-media', 'status-media', false, 52428800,
        array['image/jpeg', 'image/png', 'image/webp', 'image/gif', 'video/mp4', 'video/webm'])
on conflict (id) do update
set public = false,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "Users upload their own status media" on storage.objects;
create policy "Users upload their own status media"
    on storage.objects for insert to authenticated
    with check (
        bucket_id = 'status-media'
        and (storage.foldername(name))[1] = (select auth.uid())::text
    );

drop policy if exists "Visible statuses grant media access" on storage.objects;
create policy "Visible statuses grant media access"
    on storage.objects for select to authenticated
    using (
        bucket_id = 'status-media'
        and exists (
            select 1 from public.status_updates s
            where s.media_path = storage.objects.name
              and s.expires_at > now()
              and (
                  s.author_id = (select auth.uid())
                  or exists (
                      select 1 from public.contact_links c
                      where c.owner_id = (select auth.uid())
                          and c.contact_id = s.author_id
                  )
              )
        )
    );

drop policy if exists "Users delete their own status media" on storage.objects;
create policy "Users delete their own status media"
    on storage.objects for delete to authenticated
    using (
        bucket_id = 'status-media'
        and (storage.foldername(name))[1] = (select auth.uid())::text
    );
