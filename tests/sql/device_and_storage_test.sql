-- Test for migration 0039: field work only from the phone bound to the account, and the new plan ladder.
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); r text := ''; n int; t text;
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); l1 uuid := gen_random_uuid();
begin
  insert into companies(id,name,plan) values (c,'Demo Seeds','three');
  insert into auth.users(id,email) values (o1,'o1@x.test'),(a1,'a1@x.test');
  insert into profiles(id,company_id,email,role,status,device_id) values (o1,c,'o1@x.test','officer','active','phone-AAAA-1111'),(a1,c,'a1@x.test','admin','active',null);
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','TH-101');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (g,c,'G','V','D','TN',true,o1);
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (p,c,g,'P1',11,77,3,'Red','Borewell',o1);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by) values (l1,c,p,h,'T26-0001','Rabi',2026,f,m,10,5,1,o1);
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  begin insert into visits(id,company_id,lot_id,officer_id,visited_at,stage,crop_condition) values (gen_random_uuid(),c,l1,o1,now(),'vegetative','good');
    r := r || 'visit_no_phone_id=ALLOWED (blocked); '; exception when others then r := r || 'visit_no_phone_id=blocked (blocked); '; end;
  begin insert into visits(id,company_id,lot_id,officer_id,visited_at,stage,crop_condition,device_id) values (gen_random_uuid(),c,l1,o1,now(),'vegetative','good','phone-BBBB-2222');
    r := r || 'visit_second_phone=ALLOWED (blocked); '; exception when others then r := r || 'visit_second_phone=blocked (blocked); '; end;
  insert into visits(id,company_id,lot_id,officer_id,visited_at,stage,crop_condition,device_id) values (gen_random_uuid(),c,l1,o1,now(),'vegetative','good','phone-AAAA-1111');
  select count(*) into n from visits where lot_id = l1; r := r || 'visit_bound_phone=' || n || ' (1); ';
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,device_id) values (gen_random_uuid(),c,l1,1,current_date,10,true,o1,'phone-BBBB-2222');
    r := r || 'picking_second_phone=ALLOWED (blocked); '; exception when others then r := r || 'picking_second_phone=blocked (blocked); '; end;
  begin insert into seed_receipts(id,company_id,lot_id,received_at,received_on,seed_kg,moisture_pct,created_by) values (gen_random_uuid(),c,l1,'farm',current_date,2,8,o1);
    r := r || 'receipt_no_phone_id=ALLOWED (blocked); '; exception when others then r := r || 'receipt_no_phone_id=blocked (blocked); '; end;
  r := r || 'storage_has_room=' || storage_has_room() || ' (true); ';
  execute 'reset role';
  select string_agg(key || ':' || price_inr || ':' || officer_seats || ':' || storage_gb, ' ' order by sort) into t from plans where public and price_inr is not null;
  r := r || 'ladder=' || t || ' (three:108000:3:8 five:144000:5:12 seven:179000:7:16 ten:228000:10:22 fifteen:306000:15:32); ';
  select count(*) into n from plans where public; r := r || 'public_plans=' || n || ' (6); ';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
