-- Access-rule test. Run in the Supabase SQL editor. It always ends with an
-- error that carries the results, so everything it creates is rolled back.
-- Each result shows actual then (expected).
do $$
declare
  ca uuid := gen_random_uuid(); cb uuid := gen_random_uuid();
  a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); o2 uuid := gen_random_uuid(); o3 uuid := gen_random_uuid();
  ga1 uuid := gen_random_uuid(); ga2 uuid := gen_random_uuid(); gb1 uuid := gen_random_uuid();
  pa1 uuid := gen_random_uuid(); la1 uuid := gen_random_uuid(); v1 uuid := gen_random_uuid();
  hy uuid := gen_random_uuid(); pf uuid := gen_random_uuid(); pm uuid := gen_random_uuid();
  r text := ''; n int;
begin
  insert into companies(id,name) values (ca,'A'),(cb,'B');
  insert into auth.users(id) values (a1),(o1),(o2),(o3);
  insert into profiles(id,company_id,email,role,status) values
    (a1,ca,'a1@x.test','admin','active'),(o1,ca,'o1@x.test','officer','active'),
    (o2,ca,'o2@x.test','officer','active'),(o3,cb,'o3@x.test','officer','active');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values
    (ga1,ca,'g1','v','d','TN',true,o1),(ga2,ca,'g2','v','d','TN',true,o2),(gb1,cb,'g3','v','d','TN',true,o3);
  insert into hybrids(id,company_id,crop,name) values (hy,ca,'tomato','T');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (pf,ca,hy,'female','F1'),(pm,ca,hy,'male','M1');
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (pa1,ca,ga1,'P1',12.7,77.8,1.5,'Red','Borewell',o1);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by)
    values (la1,ca,pa1,hy,'L1','Rabi',2026,pf,pm,10,5,1.5,o1);
  select count(*) into n from grower_officers; r := r || 'auto-assigned=' || n || ' (3); ';

  execute 'set local role authenticated';

  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  select count(*) into n from growers; r := r || 'o1 growers=' || n || ' (1); ';
  select count(*) into n from lots;    r := r || 'o1 lots=' || n || ' (1); ';
  begin insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (gen_random_uuid(),ca,ga1,'P2',1,1,1,'Red','Rainfed',o1); r := r || 'o1 plot on own grower=ok (ok); ';
  exception when others then r := r || 'o1 plot on own grower=BLOCKED (ok); '; end;
  begin insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (gen_random_uuid(),ca,ga2,'P9',1,1,1,'Red','Rainfed',o1); r := r || 'o1 plot on other grower=ALLOWED (blocked); ';
  exception when others then r := r || 'o1 plot on other grower=blocked (blocked); '; end;
  begin insert into growers(id,company_id,name,village,district,state,consent,created_by) values (gen_random_uuid(),cb,'x','v','d','TN',true,o1); r := r || 'o1 grower in company B=ALLOWED (blocked); ';
  exception when others then r := r || 'o1 grower in company B=blocked (blocked); '; end;
  begin insert into visits(id,company_id,lot_id,officer_id,visited_at,stage,crop_condition) values (v1,ca,la1,o1,now(),'crossing','good'); r := r || 'o1 visit=ok (ok); ';
  exception when others then r := r || 'o1 visit=BLOCKED (ok); '; end;
  update visits set crop_condition = 'poor' where id = v1; get diagnostics n = row_count; r := r || 'o1 edit synced visit rows=' || n || ' (0); ';

  perform set_config('request.jwt.claims', json_build_object('sub',o2,'role','authenticated')::text, true);
  select count(*) into n from growers; r := r || 'o2 growers=' || n || ' (1); ';
  select count(*) into n from lots;    r := r || 'o2 lots=' || n || ' (0); ';
  select count(*) into n from visits;  r := r || 'o2 visits=' || n || ' (0); ';
  begin insert into visits(id,company_id,lot_id,officer_id,visited_at,stage,crop_condition) values (gen_random_uuid(),ca,la1,o2,now(),'crossing','good'); r := r || 'o2 visit on o1 lot=ALLOWED (blocked); ';
  exception when others then r := r || 'o2 visit on o1 lot=blocked (blocked); '; end;

  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select count(*) into n from growers; r := r || 'admin growers=' || n || ' (2); ';
  select count(*) into n from visits;  r := r || 'admin visits=' || n || ' (1); ';
  begin insert into visits(id,company_id,lot_id,officer_id,visited_at,stage,crop_condition) values (gen_random_uuid(),ca,la1,a1,now(),'crossing','good'); r := r || 'admin visit=ALLOWED (blocked); ';
  exception when others then r := r || 'admin visit=blocked (blocked); '; end;

  perform set_config('request.jwt.claims', json_build_object('sub',o3,'role','authenticated')::text, true);
  select count(*) into n from growers;  r := r || 'companyB officer growers=' || n || ' (1); ';
  select count(*) into n from lots;     r := r || 'companyB officer lots=' || n || ' (0); ';
  select count(*) into n from profiles; r := r || 'companyB officer profiles=' || n || ' (1); ';

  raise exception 'RESULTS (rolled back) %', r;
end $$;
