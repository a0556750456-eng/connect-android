-- Per-status audience controls. Existing statuses keep the default contacts audience.
alter table public.status_updates
    add column if not exists audience_mode text not null default 'contacts'
        check (audience_mode in ('contacts', 'contacts_except', 'selected')),
    add column if not exists audience_user_ids uuid[] not null default '{}'::uuid[];

create index if not exists status_updates_audience_user_ids_gin_idx
    on public.status_updates using gin (audience_user_ids);

-- Only the author, a direct recipient, or a contact included by the author's
-- selected audience can read an active status.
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
                and (
                    audience_mode = 'contacts'
                    or (
                        audience_mode = 'contacts_except'
                        and not (audience_user_ids @> array[(select auth.uid())])
                    )
                    or (
                        audience_mode = 'selected'
                        and audience_user_ids @> array[(select auth.uid())]
                    )
                )
            )
        )
    );

-- Validate that selected IDs are contacts owned by the author. This is enforced
-- by RLS, not by the Android client.
drop policy if exists "Users create their own statuses" on public.status_updates;
create policy "Users create their own statuses"
    on public.status_updates for insert to authenticated
    with check (
        author_id = (select auth.uid())
        and expires_at > now()
        and expires_at <= now() + interval '24 hours 5 minutes'
        and audience_mode in ('contacts', 'contacts_except', 'selected')
        and (
            (audience_mode = 'contacts' and cardinality(audience_user_ids) = 0)
            or (audience_mode = 'contacts_except')
            or (audience_mode = 'selected' and cardinality(audience_user_ids) > 0)
        )
        and not exists (
            select 1
            from unnest(audience_user_ids) as selected(user_id)
            where selected.user_id is null
               or selected.user_id = author_id
               or not exists (
                   select 1 from public.contact_links c
                   where c.owner_id = author_id
                     and c.contact_id = selected.user_id
               )
        )
        and (
            recipient_id is null
            or (
                forwarded_from_id is not null
                and exists (
                    select 1 from public.contact_links c
                    where c.owner_id = (select auth.uid())
                      and c.contact_id = status_updates.recipient_id
                )
            )
        )
        and (
            media_path is null
            or (storage.foldername(media_path))[1] = (select auth.uid())::text
            or (
                forwarded_from_id is not null
                and private.can_forward_status_media(forwarded_from_id, media_path)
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
                      and (
                          s.audience_mode = 'contacts'
                          or (
                              s.audience_mode = 'contacts_except'
                              and not (s.audience_user_ids @> array[(select auth.uid())])
                          )
                          or (
                              s.audience_mode = 'selected'
                              and s.audience_user_ids @> array[(select auth.uid())]
                          )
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
                      and (
                          s.audience_mode = 'contacts'
                          or (
                              s.audience_mode = 'contacts_except'
                              and not (s.audience_user_ids @> array[(select auth.uid())])
                          )
                          or (
                              s.audience_mode = 'selected'
                              and s.audience_user_ids @> array[(select auth.uid())]
                          )
                      )
                  )
              )
        )
    );
