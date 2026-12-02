-- Test for migration 0021: area (R12), crop calendar (R13), projection (R14), seed balance (R15),
-- production targets, past results and the rows the Import page writes.
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); c2 uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid();
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); f3 uuid := gen_random_uuid(); m uuid := gen_random_uuid();
  g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); l1 uuid := gen_random_uuid(); l2 uuid := gen_random_uuid(); l3 uuid := gen_random_uuid();
  r text := ''; x record; n int;
begin
  insert into companies(id,name) values (c,'A'),(c2,'B');
  insert into auth.users(id) values (a1),(o1),(x1);
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active'),(o1,c,'o1@x.test','officer','active'),(x1,c2,'x1@x.test','admin','active');
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','H1');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number,quantity_g) values (f,c,h,'female','F1',500),(f3,c,h,'female','F3',null),(m,c,h,'male','M1',null);
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (g,c,'G','V','D','TN',true,o1);
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by,boundary) values (p,c,g,'P1',11,77,3,'Red','Borewell',o1,'[[11.000,77.000],[11.000,77.001],[11.001,77.001],[11.001,77.000]]');
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,expected_yield_kg,day0,created_by) values
    (l1,c,p,h,'T26-0001','Rabi',2026,f,m,120,5,1,24,'2026-10-10',o1),
    (l2,c,p,h,'T26-0002','Rabi',2026,f,m,80,5,1,24,'2026-10-10',o1),
    (l3,c,p,h,'T26-0003','Rabi',2026,f3,m,10,5,1,24,null,o1);
  insert into past_results(company_id,season,year,crop,hybrid,expected_kg,received_kg,created_by) select c,'Rabi',2025,'tomato','H1',10,8,a1 from generate_series(1,3);

  r := r || 'area_m2=' || boundary_area_m2('[[11.000,77.000],[11.000,77.001],[11.001,77.001],[11.001,77.000]]') || ' (12137.1); ';
  r := r || 'area_2_corners=' || coalesce(boundary_area_m2('[[11,77],[11,77.001]]')::text,'null') || ' (null); ';
  r := r || 'area_junk=' || coalesce(boundary_area_m2('"x"')::text,'null') || ' (null); ';

  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select * into x from lot_projection() where id = l1;
  r := r || 'l1=' || x.projected_kg || ' ' || x.basis || ' ' || x.crossing_from || ' ' || x.preharvest_from || ' ' || x.harvest_from || ' ' || x.harvest_to || ' walked ' || x.walked_area_m2 || ' (19.2 history 2026-11-09 2026-12-20 2027-01-03 2027-02-07 walked 12137.1); ';
  select * into x from lot_projection() where id = l3;
  r := r || 'l3_no_day0=' || coalesce(x.crossing_from::text,'null') || ' ' || x.projected_kg || ' (null 19.2); ';
  select * into x from seed_balance() where id = f;
  r := r || 'seed_f=' || x.quantity_g || '/' || x.issued_g || '/' || x.balance_g || '/' || x.lots || ' (500/200.00/300.00/2); ';
  select * into x from seed_balance() where id = m;
  r := r || 'seed_m_no_stock=' || coalesce(x.balance_g::text,'null') || ' issued ' || x.issued_g || ' (null issued 15.00); ';

  -- Rows shaped the way the Import page and Plan page send them.
  begin
    insert into past_results(company_id,season,year,crop,hybrid,grower,village,area,expected_kg,received_kg,created_by) values (c,'Kharif',2024,'okra','OK-7','R Kumar','Hosur',0.5,30,26.5,a1);
    insert into hybrids(company_id,name,crop,method,code,female_code,male_code) values (c,'TH-101','tomato','hand','1234','F12A','M34B');
    insert into organisers(id,company_id,code,name,village,taluk,district,state,pincode,mobile,created_by) values (gen_random_uuid(),c,'001','S Murugan','Hosur','Hosur','Krishnagiri','TN','635109','9876543210',a1);
    insert into production_targets(company_id,season,year,hybrid_id,target_area,target_seed_kg) values (c,'Rabi',2026,h,10,200)
      on conflict (company_id,season,year,hybrid_id) do update set target_seed_kg = 250;
    insert into production_targets(company_id,season,year,hybrid_id,target_area,target_seed_kg) values (c,'Rabi',2026,h,10,250)
      on conflict (company_id,season,year,hybrid_id) do update set target_seed_kg = 250;
    update parent_lots set quantity_g = 40 where id = m;
    r := r || 'admin_import_and_plan=ok (ok); ';
  exception when others then r := r || 'admin_import_and_plan=FAILED ' || sqlerrm || ' (ok); '; end;
  select count(*) into n from production_targets; r := r || 'targets=' || n || ' (1); ';
  begin insert into past_results(company_id,season,year,crop,hybrid,received_kg,created_by) values (c,'Rabi',2025,'tomato','H',5,o1); r := r || 'past_as_someone_else=ALLOWED (blocked); '; exception when others then r := r || 'past_as_someone_else=blocked (blocked); '; end;
  begin insert into past_results(company_id,season,year,crop,hybrid,received_kg,created_by) values (c,'Rabi',2025,'tomato','H',-5,a1); r := r || 'past_negative=ALLOWED (blocked); '; exception when others then r := r || 'past_negative=blocked (blocked); '; end;
  begin insert into past_results(company_id,season,year,crop,hybrid,received_kg,created_by) values (c,'Rabi<script>',2025,'tomato','H',5,a1); r := r || 'past_script_season=ALLOWED (blocked); '; exception when others then r := r || 'past_script_season=blocked (blocked); '; end;
  begin insert into past_results(company_id,season,year,crop,hybrid,received_kg,created_by) values (c2,'Rabi',2025,'tomato','H',5,a1); r := r || 'past_other_company=ALLOWED (blocked); '; exception when others then r := r || 'past_other_company=blocked (blocked); '; end;
  begin insert into production_targets(company_id,season,year,hybrid_id,target_seed_kg) values (c,'Kharif',2026,h,0); r := r || 'target_zero=ALLOWED (blocked); '; exception when others then r := r || 'target_zero=blocked (blocked); '; end;
  begin update parent_lots set quantity_g = -1 where id = f; r := r || 'stock_negative=ALLOWED (blocked); '; exception when others then r := r || 'stock_negative=blocked (blocked); '; end;

  -- The officer: reads lots and targets, cannot plan, cannot see or add past results.
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  select count(*) into n from lot_projection(); r := r || 'officer_lots=' || n || ' (3); ';
  select count(*) into n from past_results; r := r || 'officer_past=' || n || ' (0); ';
  begin insert into production_targets(company_id,season,year,hybrid_id,target_seed_kg) values (c,'Kharif',2027,h,5); r := r || 'officer_target=ALLOWED (blocked); '; exception when others then r := r || 'officer_target=blocked (blocked); '; end;
  begin insert into past_results(company_id,season,year,crop,hybrid,received_kg,created_by) values (c,'Rabi',2025,'tomato','H',5,o1); r := r || 'officer_past_insert=ALLOWED (blocked); '; exception when others then r := r || 'officer_past_insert=blocked (blocked); '; end;
  update parent_lots set quantity_g = 1 where id = f; get diagnostics n = row_count; r := r || 'officer_stock_rows=' || n || ' (0); ';

  -- Another company sees nothing.
  perform set_config('request.jwt.claims', json_build_object('sub',x1,'role','authenticated')::text, true);
  select count(*) into n from lot_projection(); r := r || 'other_lots=' || n || ' (0); ';
  select count(*) into n from seed_balance(); r := r || 'other_seed=' || n || ' (0); ';
  select count(*) into n from past_results; r := r || 'other_past=' || n || ' (0); ';
  select count(*) into n from production_targets; r := r || 'other_targets=' || n || ' (0); ';
  execute 'reset role';

  -- An estimate, then seed in. The okra row above does not touch the tomato ratio.
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,stage,crop_condition,data) values (gen_random_uuid(),c,l2,o1,now(),11,77,'preharvest','good','{"PH02":22,"X05":140,"X06":62}');
  select * into x from lot_projection() where id = l2;
  r := r || 'l2_estimate=' || x.projected_kg || ' ' || x.basis || ' fruit ' || x.fruit_set || ' (22.0 estimate fruit 44.3); ';
  insert into seed_receipts(id,company_id,lot_id,received_at,received_on,seed_kg,moisture_pct,created_by) values (gen_random_uuid(),c,l2,'farm',current_date,18,8,o1);
  select * into x from lot_projection() where id = l2; r := r || 'l2_received=' || x.projected_kg || ' ' || x.basis || ' (18.0 received); ';
  -- The ratio now counts lot 2 as well: (24 + 18) / (30 + 24) = 0.778, so lot 1 becomes 24 x 0.778.
  select * into x from lot_projection() where id = l1; r := r || 'l1_after=' || x.projected_kg || ' (18.7); ';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
