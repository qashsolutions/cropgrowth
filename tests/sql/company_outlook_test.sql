-- Test for migration 0027: the Overview page's rows. Run in the SQL editor. It rolls itself back.
do $$
declare c uuid := gen_random_uuid(); c2 uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid();
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); l1 uuid := gen_random_uuid(); l2 uuid := gen_random_uuid(); og uuid := gen_random_uuid();
  r text := ''; x record; n int; t date := india_today();
begin
  insert into companies(id,name) values (c,'A'),(c2,'B');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(x1,'x1@x.test');
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active'),(o1,c,'o1@x.test','officer','active'),(x1,c2,'x1@x.test','admin','active');
  insert into organisers(id,company_id,code,name,village,district,state,created_by) values (og,c,'001','S Murugan','Hosur','Krishnagiri','TN',o1);
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','TH-101');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  insert into growers(id,company_id,name,village,district,state,consent,created_by,organiser_id) values (g,c,'R Selvam','Hosur','Krishnagiri','TN',true,o1,og);
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (p,c,g,'Plot 1',11,77,3,'Red','Borewell',o1);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,expected_yield_kg,day0,created_by) values
    (l1,c,p,h,'T26-0001','Rabi',2026,f,m,10,5,1.5,24,t - 52,o1), (l2,c,p,h,'T26-0002','Rabi',2026,f,m,10,5,1,24,null,o1);
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  -- Tomato, day 52 of a 120-day season whose harvest starts on day 85: 33 days to harvest, 43% through.
  select * into x from company_outlook() where id = l1;
  r := r || 'lot=' || x.state || '/' || x.district || '/' || x.village || '/' || x.officers || '/' || x.organiser || '/' || x.grower || ' ' || x.crop || ' ' || x.stage || ' day ' || x.day_no || ' area ' || x.area || ' ' || x.area_unit || ' harvest in ' || x.days_to_harvest || ' progress ' || x.progress_pct || ' (TN/Krishnagiri/Hosur/o1@x.test/001 · S Murugan/R Selvam tomato crossing day 52 area 1.50 acre harvest in 33 progress 43); ';
  select * into x from company_outlook() where id = l2;
  r := r || 'no_day0=' || coalesce(x.days_to_harvest::text,'null') || ' ' || coalesce(x.progress_pct::text,'null') || ' ' || coalesce(x.day_no::text,'null') || ' (null null null); ';
  perform set_config('request.jwt.claims', json_build_object('sub',x1,'role','authenticated')::text, true);
  select count(*) into n from company_outlook(); r := r || 'other_company=' || n || ' (0); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
