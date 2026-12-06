-- "Ask the officer": a note the office pins to a lot for the officer who works it. The officer must tap it away
-- (seen), then answer it (done, with a reply). The office sees every note it sent and any left unanswered for
-- 24 hours. Rule R20. Fields AK01 to AK04. Additive only (hard rule 4).
create table asks (
  id          uuid primary key default gen_random_uuid(),
  company_id  uuid not null references companies(id),
  lot_id      uuid not null references lots(id),
  officer_id  uuid not null references profiles(id),
  text        text not null check (length(btrim(text)) between 3 and 160),
  created_by  uuid not null references profiles(id),
  created_at  timestamptz not null default now(),
  seen_at     timestamptz,
  done_at     timestamptz,
  reply       text check (reply is null or length(reply) <= 300)
);
create index asks_company on asks (company_id, done_at);
create index asks_officer on asks (officer_id, done_at);
alter table asks enable row level security;
grant select, insert, update on asks to authenticated;

-- Read: the office reads all of its company's notes; an officer reads only the notes sent to them.
create policy asks_read on asks for select to authenticated
  using (company_id = (select my_company()) and ((select my_role()) in ('owner', 'admin', 'manager') or officer_id = (select auth.uid())));
-- Send: owners, admins and managers only, signed as themselves.
create policy asks_send on asks for insert to authenticated
  with check (company_id = (select my_company()) and created_by = (select auth.uid()) and (select my_role()) in ('owner', 'admin', 'manager'));
-- Answer: the officer it was sent to (the guard below limits what they may change); the office may also edit.
create policy asks_answer on asks for update to authenticated
  using (company_id = (select my_company()) and ((select my_role()) in ('owner', 'admin', 'manager') or officer_id = (select auth.uid())))
  with check (company_id = (select my_company()));

create function asks_guard() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' then
    -- The note must go to an active officer of this company who can see the lot's grower.
    if not exists (select 1 from profiles p where p.id = new.officer_id and p.company_id = new.company_id and p.role = 'officer' and p.status <> 'revoked') then
      raise exception 'Send it to an officer of this company'; end if;
    if not exists (select 1 from lots l where l.id = new.lot_id and l.company_id = new.company_id) then raise exception 'Lot not found'; end if;
    new.seen_at := null; new.done_at := null; new.reply := null; new.created_at := now();
    return new;
  end if;
  if (select role from profiles where id = auth.uid()) = 'officer' then
    -- An officer may only mark it seen, mark it done, and reply. Nothing else changes.
    if new.text is distinct from old.text or new.lot_id is distinct from old.lot_id or new.officer_id is distinct from old.officer_id
       or new.created_by is distinct from old.created_by or new.created_at is distinct from old.created_at or new.company_id is distinct from old.company_id then
      raise exception 'Officers can only answer a note'; end if;
    if new.done_at is not null and length(btrim(coalesce(new.reply, ''))) < 2 then raise exception 'Write a short reply'; end if;
    if new.done_at is not null and new.seen_at is null then new.seen_at := new.done_at; end if;
  end if;
  return new;
end
$$;
create trigger asks_guard before insert or update on asks for each row execute function asks_guard();
revoke execute on function asks_guard() from public, anon, authenticated;

-- For the office's Today page: notes with no answer 24 hours after they were sent (rule R20). Row rules apply.
create function asks_overdue() returns table (id uuid, lot_id uuid, lot_code text, grower text, officer text, text text, created_at timestamptz, hours_waiting int, seen boolean)
language sql stable security invoker set search_path = public as $$
  select a.id, a.lot_id, l.lot_code, g.name, coalesce(nullif(btrim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')), ''), p.email),
         a.text, a.created_at, floor(extract(epoch from now() - a.created_at) / 3600)::int, a.seen_at is not null
  from asks a join lots l on l.id = a.lot_id join plots pl on pl.id = l.plot_id join growers g on g.id = pl.grower_id join profiles p on p.id = a.officer_id
  where a.done_at is null and a.created_at <= now() - interval '24 hours'
  order by a.created_at
$$;
revoke execute on function asks_overdue() from public, anon;
grant execute on function asks_overdue() to authenticated;
