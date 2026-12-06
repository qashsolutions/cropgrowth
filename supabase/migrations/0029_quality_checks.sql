-- Rule R18. Each company has its own quality checks for a picking: five built-in ones (four on to
-- start with) and up to two of its own. The admin ranks them, weights them and switches them on or off.
-- The officer rates each Good, Fair or Poor; the picking gets one weighted score out of 100.
-- Checks are never deleted, only switched off, so old pickings keep pointing at something.
create table quality_checks (
  id         uuid primary key default gen_random_uuid(),
  company_id uuid not null references companies(id),
  key        text check (key in ('maturity', 'purity', 'disease', 'ripening', 'soundness')),   -- null: the company's own
  label      text not null check (length(btrim(label)) between 2 and 40),
  hint       text check (hint is null or length(hint) <= 120),
  sort       int  not null default 0,
  weight     int  not null default 20 check (weight between 0 and 100),
  active     boolean not null default true,
  created_at timestamptz not null default now(),
  unique (company_id, label)
);
create unique index quality_checks_builtin on quality_checks (company_id, key) where key is not null;
create index quality_checks_company on quality_checks (company_id, sort);
alter table quality_checks enable row level security;
create policy qc_read on quality_checks for select to authenticated using (company_id = (select my_company()));
create policy qc_add on quality_checks for insert to authenticated with check (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin') and key is null);
create policy qc_change on quality_checks for update to authenticated
  using (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin'))
  with check (company_id = (select my_company()) and (select my_role()) in ('owner', 'admin'));
grant select, insert, update on quality_checks to authenticated;

create function quality_checks_guard() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' and new.key is null and (select count(*) from quality_checks q where q.company_id = new.company_id and q.key is null) >= 2 then
    raise exception 'A company can add 2 checks of its own';
  end if;
  if tg_op = 'UPDATE' and (new.key is distinct from old.key or new.company_id <> old.company_id) then raise exception 'This cannot be changed'; end if;
  new.label := btrim(new.label);
  return new;
end
$$;
create trigger quality_checks_guard before insert or update on quality_checks for each row execute function quality_checks_guard();

create function seed_quality_checks(p_company uuid) returns void language sql security definer set search_path = public as $$
  insert into quality_checks (company_id, key, label, hint, sort, weight, active) values
    (p_company, 'maturity',  'Fruit maturity',               'Fruit is fully ripe. Not early, not rotting.',          1, 25, true),
    (p_company, 'purity',    'Genetic purity',               'Off-type plants are out. Only tagged fruit is picked.', 2, 25, true),
    (p_company, 'disease',   'Disease free',                 'Plants and fruit show no disease.',                     3, 25, true),
    (p_company, 'ripening',  'Even ripening and plant shape','Fruit ripens together. Plants stand well.',             4, 25, true),
    (p_company, 'soundness', 'Sound fruit and handling',     'No bruises or pest damage. Extraction is on time.',     5, 20, false)
  on conflict do nothing
$$;
revoke execute on function seed_quality_checks(uuid) from public, anon, authenticated;
select seed_quality_checks(id) from companies;
create function seed_quality_checks_for_new() returns trigger language plpgsql security definer set search_path = public as $$
begin perform seed_quality_checks(new.id); return new; end
$$;
create trigger companies_quality_checks after insert on companies for each row execute function seed_quality_checks_for_new();

-- Fields H07 (the ratings, check id -> Good, Fair or Poor) and H08 (the score).
alter table pickings add column checks jsonb;
alter table pickings add column quality_score numeric(5,1);

create function quality_score(p_company uuid, p_checks jsonb) returns numeric language sql stable security definer set search_path = public as $$
  select round(sum(q.weight * case r.value when 'Good' then 100 when 'Fair' then 50 else 0 end)::numeric / nullif(sum(q.weight), 0), 1)
  from jsonb_each_text(coalesce(p_checks, '{}'::jsonb)) r join quality_checks q on q.id::text = r.key and q.company_id = p_company
$$;
revoke execute on function quality_score(uuid, jsonb) from public, anon;
grant execute on function quality_score(uuid, jsonb) to authenticated;

-- The server works the score out itself; whatever score a phone sends is ignored.
create function picking_checks_guard() returns trigger language plpgsql security definer set search_path = public as $$
declare k text; v text;
begin
  if new.checks is null then new.quality_score := null; return new; end if;
  if jsonb_typeof(new.checks) <> 'object' then raise exception 'Quality checks are not valid'; end if;
  if (select count(*) from jsonb_object_keys(new.checks)) > 7 then raise exception 'Too many quality checks'; end if;
  for k, v in select * from jsonb_each_text(new.checks) loop
    if v not in ('Good', 'Fair', 'Poor') then raise exception 'A quality check must be Good, Fair or Poor'; end if;
    if not exists (select 1 from quality_checks q where q.id::text = k and q.company_id = new.company_id) then raise exception 'A quality check is not on the company list'; end if;
  end loop;
  new.quality_score := quality_score(new.company_id, new.checks);
  return new;
end
$$;
create trigger picking_checks_guard before insert or update of checks on pickings for each row execute function picking_checks_guard();
