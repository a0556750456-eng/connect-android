-- Allow a status to be forwarded privately to one existing contact.
alter table public.status_updates
    add column if not exists recipient_id uuid references auth.users(id) on delete cascade,
    add column if not exists forwarded_from_id uuid references public.status_updates(id) on delete set null;

drop policy if exists "Status author and contacts can read active statuses" on public.status_updates;
create policy "Status author and contacts can read active statuses"
    on public.status_updates for select to authenticated
    using (
        expires_at > now()
        and (
            author_id = (select auth.uid())
            or recipient_id = (select auth.uid())
            or (
                recipient_id is null
                and exists (
                    select 1 from public.contact_links c
                    where c.owner_id = (select auth.uid())
                      and c.contact_id = status_updates.author_id
                )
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
        and (
            recipient_id is null
            or (
                forwarded_from_id is not null
                and exists (
                    select 1 from public.contact_links c
                    where c.owner_id = (select auth.uid())
                      and c.contact_id = recipient_id
                )
            )
        )
        and (
            media_path is null
            or (storage.foldername(media_path))[1] = (select auth.uid())::text
            or (
                forwarded_from_id is not null
                and exists (
                    select 1 from public.status_updates source
                    where source.id = status_updates.forwarded_from_id
                      and source.media_path = status_updates.media_path
                      and source.expires_at > now()
                      and (
                          source.author_id = (select auth.uid())
                          or source.recipient_id = (select auth.uid())
                          or (
                              source.recipient_id is null
                              and exists (
                                  select 1 from public.contact_links c
                                  where c.owner_id = (select auth.uid())
                                    and c.contact_id = source.author_id
                              )
                          )
                      )
                )
            )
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
                  or s.recipient_id = (select auth.uid())
                  or (
                      s.recipient_id is null
                      and exists (
                          select 1 from public.contact_links c
                          where c.owner_id = (select auth.uid())
                          and c.contact_id = s.author_id
                      )
                  )
              )
        )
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
                  or s.recipient_id = (select auth.uid())
                  or (
                      s.recipient_id is null
                      and exists (
                          select 1 from public.contact_links c
                          where c.owner_id = (select auth.uid())
                          and c.contact_id = s.author_id
                      )
                  )
              )
        )
    );
