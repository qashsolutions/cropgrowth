-- Test for migration 0042: the admin Home page's rows (company_tree). Run in the SQL editor. It rolls itself back.
-- Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); c2 uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); o2 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid();
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); g1 uuid := gen_random_uuid(); g2 uuid := gen_random_uuid();
  p1 uuid := gen_random_uuid(); p2 uuid := gen_random_uuid(); l1 uuid := gen_random_uuid(); l2 uuid := gen_random_uuid(); og uuid := gen_random_uuid();
  r text := ''; j jsonb; x record; n int; t date := india_today();
begin
  insert into companies(id,name) values (c,'A'),(c2,'B');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(o2,'o2@x.test'),(x1,'x1@x.test');
  insert into profiles(id,company_id,email,role,status,first_name,last_name,device_id) values
    (a1,c,'a1@x.test','admin','active','Asha','Admin',null),(o1,c,'o1@x.test','officer','active','Ravi','Kumar','phone-0001'),
    (o2,c,'o2@x.test','officer','active','Meena','Patil','phone-0002'),(x1,c2,'x1@x.test','admin','active',null,null,null);
  insert into organisers(id,company_id,code,name,village,district,state,created_by) values (og,c,'001','S Murugan','Hosur','Krishnagiri','TN',a1);
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','TH-101');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  insert into growers(id,company_id,name,village,district,state,consent,created_by,organiser_id) values
    (g1,c,'R Selvam','Hosur','Krishnagiri','TN',true,o1,og),(g2,c,'D Pawar','Jalna','Jalna','MH',true,o2,null);
  insert into grower_officers(company_id,grower_id,officer_id) values (c,g1,o1),(c,g2,o2) on conflict do nothing;
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values
    (p1,c,g1,'Plot 1',11,77,3,'Red','Borewell',o1),(p2,c,g2,'Plot 1',19,75,2,'Black','Canal',o2);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,expected_yield_kg,day0,created_by) values
    (l1,c,p1,h,'T26-0001','Rabi',2026,f,m,10,5,1.5,24,t - 52,o1), (l2,c,p2,h,'T26-0002','Rabi',2026,f,m,10,5,1,24,t - 10,o2);
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,on_site,stage,crop_condition,device_id) values
    (gen_random_uuid(),c,l1,o1,now() - interval '1 day',11,77,true,'crossing','good','phone-0001'),(gen_random_uuid(),c,l1,o1,now() - interval '2 days',11.1,77,false,'crossing','fair','phone-0001');
  -- One picking rated Good on every check (score 100), one picking with no ratings (no score).
  select jsonb_object_agg(id::text, 'Good') into j from quality_checks where company_id = c;
  insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,device_id,checks) values
    (gen_random_uuid(),c,l1,1,t - 1,100,true,o1,'phone-0001',j),(gen_random_uuid(),c,l1,2,t,100,true,o1,'phone-0001',null);
  insert into asks(company_id,lot_id,officer_id,text,created_by) values (c,l1,o1,'Send two photos.',a1);
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select count(*) into n from company_tree(); r := r || 'admin_lots=' || n || ' (2); ';
  select * into x from company_tree() where id = l1;
  r := r || 'tree=' || x.state || '/' || x.officer || '/' || x.organiser || '/' || x.grower || '/' || x.lot_code || ' (TN/Ravi Kumar/S Murugan/R Selvam/T26-0001); ';
  r := r || 'ids_match=' || (x.officer_id = o1 and x.organiser_id = og and x.grower_id = g1) || ' (true); ';
  r := r || 'visits_7d=' || x.visits_7d || '/' || x.on_site_7d || ' (2/1); quality=' || coalesce(x.quality::text,'null') || ' (100); pickings=' || x.pickings || ' (2); open_asks=' || x.open_asks || ' (1); ';
  r := r || 'pin=' || (select pin_lat || ',' || pin_lng from lot_pins() where id = l1) || ' (11,77); pins=' || (select count(*) from lot_pins()) || ' (2); ';
  select * into x from company_tree() where id = l2;
  r := r || 'no_organiser=' || x.organiser || ' (No organiser); no_quality=' || coalesce(x.quality::text,'null') || ' (null); ';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  -- The admin views it is built on return nothing to an officer, so an officer sees no rows here at all.
  r := r || 'officer_sees=' || coalesce((select string_agg(lot_code, ',') from company_tree()), 'none') || ' (none); ';
  r := r || 'officer_pins=' || (select count(*) from lot_pins()) || ' (0); ';
  perform set_config('request.jwt.claims', json_build_object('sub',x1,'role','authenticated')::text, true);
  select count(*) into n from company_tree(); r := r || 'other_company=' || n || ' (0); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
