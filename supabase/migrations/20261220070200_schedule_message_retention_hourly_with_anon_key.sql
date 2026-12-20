select cron.unschedule(jobid) from cron.job where jobname = 'connect-retention-hourly';
select cron.schedule(
  'connect-retention-hourly',
  '15 * * * *',
  $job$
    select net.http_post(
      url := (select decrypted_secret from vault.decrypted_secrets where name = 'connect_project_url') || '/functions/v1/retention-cleanup',
      headers := jsonb_build_object(
        'Content-Type', 'application/json',
        'apikey', (select decrypted_secret from vault.decrypted_secrets where name = 'connect_anon_key'),
        'x-retention-key', (select decrypted_secret from vault.decrypted_secrets where name = 'connect_retention_key')
      ),
      body := '{}'::jsonb
    );
  $job$
);
