-- Guardrail test: one-phone rule, on-site check, sharing flags, photo storage.
-- Run in the Supabase SQL editor. Ends with an error carrying the results,
-- so everything is rolled back. Each result shows actual then (expected).
do $$
declare
  ca uuid := gen_random_uuid(); cb uuid := gen_random_uuid();
  a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); o2 uuid := gen_random_uuid(); o3 uuid := gen_random_uuid();
  ga1 uuid := gen_random_uuid(); pa1 uuid := gen_random_uuid(); pa2 uuid := gen_random_uuid();
  la1 uuid := gen_random_uuid(); la2 uuid := gen_random_uuid();
  v1 uuid := gen_random_uuid(); v2 uuid := gen_random_uuid(); v3 uuid := gen_random_uuid();
  hy uuid := gen_random_uuid(); pf uuid := gen_random_uuid(); pm uuid := gen_random_uuid();
  t0 timestamptz := '2026-12-01 09:00+05:30';
  r text := ''; n int; s text; b boolean;
begin
  insert into companies(id,name) values (ca,'A'),(cb,'B');
  insert into auth.users(id) values (a1),(o1),(o2),(o3);
  insert into profiles(id,company_id,email,role,status) values
    (a1,ca,'a1@x.test','admin','active'),(o1,ca,'o1@x.test','officer','invited'),
    (o2,ca,'o2@x.test','officer','active'),(o3,cb,'o3@x.test','officer','active');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (ga1,ca,'g1','v','d','TN',true,o1);
  insert into hybrids(id,company_id,crop,name) values (hy,ca,'tomato','T');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (pf,ca,hy,'female','F1'),(pm,ca,hy,'male','M1');
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values
    (pa1,ca,ga1,'P1',12.7,77.8,1.5,'Red','Borewell',o1),(pa2,ca,ga1,'P2',13.0827,80.2707,1,'Red','Rainfed',o1);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by) values
    (la1,ca,pa1,hy,'L1','Rabi',2026,pf,pm,10,5,1.5,o1),(la2,ca,pa2,hy,'L2','Rabi',2026,pf,pm,10,5,1,o1);
  r := r || 'BLR-MAA km=' || round(haversine_m(12.9716,77.5946,13.0827,80.2707)/1000) || ' (about 290); ';

  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  r := r || 'first phone=' || register_device('device-AAAA1') || ' (bound); ';
  r := r || 'same phone=' || register_device('device-AAAA1') || ' (ok); ';
  r := r || 'second phone=' || register_device('device-BBBB2') || ' (blocked); ';
  select count(*) into n from profiles where id = o1 and status = 'active'; r := r || 'now active=' || n || ' (1); ';
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,stage,crop_condition) values (v1,ca,la1,o1,t0,12.7,77.8,'crossing','good');
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,stage,crop_condition) values (v2,ca,la1,o1,t0 + interval '2 hours',12.71,77.8,'crossing','good');
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,stage,crop_condition) values (v3,ca,la2,o1,t0 + interval '150 minutes',13.0827,80.2707,'crossing','good');
  select on_site into b from visits where id = v1; r := r || 'at pin on_site=' || b || ' (true); ';
  select on_site into b from visits where id = v2; r := r || '1.1km away on_site=' || b || ' (false); ';
  select on_site into b from visits where id = v3; r := r || 'far plot at its pin on_site=' || b || ' (true); ';
  begin insert into storage.objects(bucket_id,name,owner_id) values ('visit-photos', ca || '/' || v1 || '/p1.jpg', o1::text); r := r || 'photo upload own company=ok (ok); ';
  exception when others then r := r || 'photo upload own company=FAILED ' || sqlerrm || ' (ok); '; end;
  begin insert into storage.objects(bucket_id,name,owner_id) values ('visit-photos', cb || '/' || v1 || '/p1.jpg', o1::text); r := r || 'photo upload other company=ALLOWED (blocked); ';
  exception when others then r := r || 'photo upload other company=blocked (blocked); '; end;
  begin insert into storage.objects(bucket_id,name,owner_id) values ('visit-selfies', ca || '/' || v1 || '/selfie.jpg', o1::text); r := r || 'selfie upload=ok (ok); ';
  exception when others then r := r || 'selfie upload=FAILED ' || sqlerrm || ' (ok); '; end;
  select count(*) into n from storage.objects where bucket_id = 'visit-selfies'; r := r || 'officer reads selfies=' || n || ' (0); ';
  select count(*) into n from flags; r := r || 'officer reads flags=' || n || ' (0); ';

  perform set_config('request.jwt.claims', json_build_object('sub',o2,'role','authenticated')::text, true);
  select count(*) into n from storage.objects where bucket_id = 'visit-photos'; r := r || 'other officer reads photos=' || n || ' (0); ';
  begin s := move_device(o1); r := r || 'officer moves phone=ALLOWED (blocked); ';
  exception when others then r := r || 'officer moves phone=blocked (blocked); '; end;

  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select count(*) into n from storage.objects where bucket_id = 'visit-photos';  r := r || 'admin reads photos=' || n || ' (1); ';
  select count(*) into n from storage.objects where bucket_id = 'visit-selfies'; r := r || 'admin reads selfies=' || n || ' (1); ';
  select count(*) into n from flags where kind = 'off_site'; r := r || 'off_site flags=' || n || ' (1); ';
  select count(*) into n from flags where kind = 'sharing';  r := r || 'sharing flags=' || n || ' (2); ';
  r := r || 'admin moves phone=' || move_device(o1) || ' (moved); ';
  select count(*) into n from profiles where id = o1 and device_id is null; r := r || 'phone cleared=' || n || ' (1); ';

  perform set_config('request.jwt.claims', json_build_object('sub',o3,'role','authenticated')::text, true);
  select count(*) into n from storage.objects; r := r || 'company B reads any file=' || n || ' (0); ';

  raise exception 'RESULTS (rolled back) %', r;
end $$;
