-- Runs rule R17 once a day at 09:00 India time (03:30 UTC).
create extension if not exists pg_cron;
select cron.schedule('queue-grace-reminders', '30 3 * * *', $$select public.queue_reminders()$$);
