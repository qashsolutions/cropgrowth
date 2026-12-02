-- Load test with mock data. Run in the SQL editor. It rolls itself back; nothing is kept.
-- Set n_off to the plan's officer count: Seasonal 3, Starter 10, Growth 50.
-- Mock size per officer: 50 growers, 50 plots, 50 lots, 16 visits per lot (one season).
-- Growth takes about 90 seconds, nearly all of it creating the 40,000 mock visits.
-- Reads are timed as a signed-in admin and as one officer, through the access rules.
-- Limits: one connection (no test of many phones at once), no photos, counts only (no download time).
do $$
declare n_off int := 50; lots_per int := 50; visits_per int := 16;
  c uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); one uuid;
  t0 timestamptz; r text := ''; n bigint; ms numeric; s0 bigint; s1 bigint;
begin
  s0 := pg_total_relation_size('visits') + pg_total_relation_size('lots') + pg_total_relation_size('plots') + pg_total_relation_size('growers') + pg_total_relation_size('flags');
  insert into companies(id,name,officer_seat_limit,admin_seat_limit) values (c,'Load test', n_off, 2);
  create temp table off(id uuid, k int) on commit drop;
  insert into off select gen_random_uuid(), g from generate_series(1, n_off) g;
  select id into one from off where k = 1;
  insert into auth.users(id) select id from off; insert into auth.users(id) values (a1);
  insert into profiles(id,company_id,email,role,status) select id, c, 'o' || k || '@load.test', 'officer', 'active' from off;
  insert into profiles(id,company_id,email,role,status) values (a1,c,'admin@load.test','admin','active');
  insert into hybrids(id,company_id,crop,name,code) values (h,c,'tomato','H1','1234');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  create temp table gr(id uuid, officer uuid, k int) on commit drop;
  insert into gr select gen_random_uuid(), o.id, (o.k - 1) * lots_per + j from off o, generate_series(1, lots_per) j;
  insert into growers(id,company_id,name,village,district,state,consent,created_by) select id, c, 'Grower ' || k, 'V', 'D', (array['TN','KA','AP','TS','MH'])[1 + k % 5], true, officer from gr;
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) select gen_random_uuid(), c, id, 'Plot 1', 11 + (k % 50) * 0.0005, 77 + (k % 50) * 0.0005, 1.5, 'Red', 'Borewell', officer from gr;
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,day0,created_by)
    select gen_random_uuid(), c, p.id, h, 'T26-' || lpad(g.k::text,5,'0'), 'Rabi', 2026, f, m, 10, 5, 1.5, current_date - 60, g.officer from gr g join plots p on p.grower_id = g.id;
  t0 := clock_timestamp();
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,accuracy_m,stage,suggested_stage,crop_condition,data)
    select gen_random_uuid(), c, l.id, l.created_by, now() - (v * interval '20 hours') - (random() * interval '2 hours'), p.pin_lat + 0.0001, p.pin_lng, 5, 'crossing', 'crossing', 'good', jsonb_build_object('X05', 140, 'X06', 62)
    from lots l join plots p on p.id = l.plot_id, generate_series(1, visits_per) v where l.company_id = c;
  get diagnostics n = row_count; ms := extract(epoch from clock_timestamp() - t0) * 1000;
  r := r || ' visits=' || n || ' ms_per_visit=' || round(ms / n, 2);
  s1 := pg_total_relation_size('visits') + pg_total_relation_size('lots') + pg_total_relation_size('plots') + pg_total_relation_size('growers') + pg_total_relation_size('flags');
  r := r || ' db_growth_mb=' || round((s1 - s0) / 1048576.0, 1);
  analyze visits; analyze lots; analyze growers; analyze plots; analyze grower_officers; analyze flags;
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  t0 := clock_timestamp(); perform count(*) from visits; r := r || ' admin_all_visits_ms=' || round(extract(epoch from clock_timestamp() - t0) * 1000);
  t0 := clock_timestamp(); select count(*) into n from lot_overview_team(); r := r || ' admin_team_rows=' || n || ' admin_team_ms=' || round(extract(epoch from clock_timestamp() - t0) * 1000);
  perform set_config('request.jwt.claims', json_build_object('sub',one,'role','authenticated')::text, true);
  t0 := clock_timestamp(); perform count(*) from growers; perform count(*) from plots; select count(*) into n from lots; perform count(*) from visits;
  r := r || ' officer_lots=' || n || ' officer_sync_read_ms=' || round(extract(epoch from clock_timestamp() - t0) * 1000);
  t0 := clock_timestamp(); perform count(*) from lot_overview_team(); r := r || ' officer_my_lots_ms=' || round(extract(epoch from clock_timestamp() - t0) * 1000);
  t0 := clock_timestamp();
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,stage,suggested_stage,crop_condition,data) select gen_random_uuid(), c, l.id, one, now(), 11.0001, 77, 'crossing', 'crossing', 'good', '{"X05":140,"X06":62}' from lots l limit 1;
  r := r || ' one_visit_save_ms=' || round(extract(epoch from clock_timestamp() - t0) * 1000, 1);
  execute 'reset role';
  raise exception 'RESULTS (rolled back) officers=% %', n_off, r;
end $$;
