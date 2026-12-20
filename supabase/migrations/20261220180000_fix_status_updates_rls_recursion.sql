-- Break the status_updates INSERT policy self-reference without weakening privacy.
-- The helper is private, checks auth.uid(), and only validates a source status
-- that the caller is already allowed to view and whose media path is identical.

create or replace function private.can_forward_status_media(
    p_source_status_id uuid,
    p_media_path text
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select
        (select auth.uid()) is not null
        and exists (
            select 1
            from public.status_updates source
            where source.id = p_source_status_id
              and source.media_path = p_media_path
              and source.expires_at > now()
              and (
                  source.author_id = (select auth.uid())
                  or source.recipient_id = (select auth.uid())
                  or (
                      source.recipient_id is null
                      and exists (
                          select 1
                          from public.contact_links c
                          where c.owner_id = (select auth.uid())
                            and c.contact_id = source.author_id
                      )
                  )
              )
        );
$$;

revoke all on function private.can_forward_status_media(uuid, text) from public, anon;
grant usage on schema private to authenticated;
grant execute on function private.can_forward_status_media(uuid, text) to authenticated;

drop policy if exists "Users create their own statuses" on public.status_updates;

create policy "Users create their own statuses"
    on public.status_updates
    for insert
    to authenticated
    with check (
        author_id = (select auth.uid())
        and expires_at > now()
        and expires_at <= now() + interval '24 hours 5 minutes'
        and (
            recipient_id is null
            or (
                forwarded_from_id is not null
                and exists (
                    select 1
                    from public.contact_links c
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
