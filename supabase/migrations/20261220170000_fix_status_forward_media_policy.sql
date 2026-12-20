-- Correctly correlate forwarded media to the source status visible to the forwarding user.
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
                      and c.contact_id = status_updates.recipient_id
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
