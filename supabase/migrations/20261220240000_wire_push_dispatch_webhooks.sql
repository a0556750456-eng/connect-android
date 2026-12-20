-- Connect push delivery: invoke the Edge Function for new messages and call events.
-- Configure these two Vault secrets before expecting delivery:
--   project_url         = https://<your-project-ref>.supabase.co
--   push_webhook_secret = a long random value; also set it as the
--                         PUSH_WEBHOOK_SECRET Edge Function secret.
-- Never commit either value to the repository.

create extension if not exists pg_net with schema extensions;

create or replace function public.dispatch_connect_push_webhook()
returns trigger
language plpgsql
security definer
set search_path = public, vault, extensions, net
as $$
declare
    project_url text;
    webhook_secret text;
    event_payload jsonb;
begin
    select decrypted_secret into project_url
      from vault.decrypted_secrets
     where name = 'project_url'
     limit 1;

    select decrypted_secret into webhook_secret
      from vault.decrypted_secrets
     where name = 'push_webhook_secret'
     limit 1;

    if coalesce(project_url, '') = '' or coalesce(webhook_secret, '') = '' then
        raise warning 'Connect push webhook is not configured: add project_url and push_webhook_secret to Vault';
        return new;
    end if;

    event_payload := jsonb_build_object(
        'type', tg_op,
        'schema', tg_table_schema,
        'table', tg_table_name,
        'record', to_jsonb(new)
    );

    if tg_op = 'UPDATE' then
        event_payload := event_payload || jsonb_build_object('old_record', to_jsonb(old));
    end if;

    perform net.http_post(
        url := rtrim(project_url, '/') || '/functions/v1/push-dispatch',
        headers := jsonb_build_object(
            'Content-Type', 'application/json',
            'x-push-webhook-secret', webhook_secret
        ),
        body := event_payload,
        timeout_milliseconds := 5000
    );

    return new;
end;
$$;

drop trigger if exists connect_push_on_message_insert on public.messages;
create trigger connect_push_on_message_insert
after insert on public.messages
for each row
execute function public.dispatch_connect_push_webhook();

drop trigger if exists connect_push_on_call_insert on public.call_sessions;
create trigger connect_push_on_call_insert
after insert on public.call_sessions
for each row
execute function public.dispatch_connect_push_webhook();

drop trigger if exists connect_push_on_call_status_update on public.call_sessions;
create trigger connect_push_on_call_status_update
after update of status on public.call_sessions
for each row
when (old.status is distinct from new.status)
execute function public.dispatch_connect_push_webhook();
