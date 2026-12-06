-- Test for migrations 0031 and 0032: the seed receipt's number and check code (rule R19), hand-over, list and check.
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); c2 uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid();
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); l1 uuid := gen_random_uuid();
  rid uuid := '3f2a91bc-4d5e-4f60-8a71-9b2c3d4e5f60'; r text := ''; n int; t text;
begin
  insert into companies(id,name) values (c,'Demo Seeds'),(c2,'B');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(x1,'x1@x.test');
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active'),(o1,c,'o1@x.test','officer','active'),(x1,c2,'x1@x.test','admin','active');
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','TH-101');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (g,c,'G','V','D','TN',true,o1);
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (p,c,g,'P1',11,77,3,'Red','Borewell',o1);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by) values (l1,c,p,h,'T26-0001','Rabi',2026,f,m,10,5,1,o1);

  -- R19 worked example.
  r := r || 'number=' || receipt_no(rid) || ' (R-3F2A9-1BC4D); code=' || receipt_code(rid) || ' (3D4E5F60); ';
  r := r || 'qr=' || receipt_qr('R-3F2A9-1BC4D','3D4E5F60','') || ' (CROPGROWTH RECEIPT R-3F2A9-1BC4D CODE 3D4E5F60); qr_link=' || receipt_qr('R-3F2A9-1BC4D','3D4E5F60','https://cropgrowth.app/') || ' (https://cropgrowth.app/check?r=R-3F2A9-1BC4D&c=3D4E5F60); ';
  begin insert into seed_receipts(id,company_id,lot_id,received_at,received_on,seed_kg,moisture_pct,created_by,handed_by,handed_name) values (gen_random_uuid(),c,l1,'farm',current_date,19.8,8,o1,'Driver','Someone'); r := r || 'bad_handed_by=ALLOWED (blocked); '; exception when others then r := r || 'bad_handed_by=blocked (blocked); '; end;
  begin insert into seed_receipts(id,company_id,lot_id,received_at,received_on,seed_kg,moisture_pct,created_by,signature) values (gen_random_uuid(),c,l1,'farm',current_date,19.8,8,o1,'<svg onload=x>'); r := r || 'bad_signature=ALLOWED (blocked); '; exception when others then r := r || 'bad_signature=blocked (blocked); '; end;
  begin insert into seed_receipts(id,company_id,lot_id,received_at,received_on,seed_kg,moisture_pct,created_by,receipt_no) values (gen_random_uuid(),c,l1,'farm',current_date,19.8,8,o1,'R-FAKE1-FAKE2'); r := r || 'own_number=ALLOWED (blocked); '; exception when others then r := r || 'own_number=blocked (blocked); '; end;
  insert into seed_receipts(id,company_id,lot_id,received_at,received_on,seed_kg,moisture_pct,created_by,handed_by,handed_name,signature) values (rid,c,l1,'farm',current_date,19.8,8,o1,'Grower','S. Murugan','M40 120 L52 118 L70 96');
  insert into seed_receipts(id,company_id,lot_id,received_at,received_on,seed_kg,moisture_pct,created_by) values (gen_random_uuid(),c,l1,'farm',current_date,2,9,o1);
  select receipt_no || '/' || check_code into t from seed_receipts where id = rid; r := r || 'stored=' || t || ' (R-3F2A9-1BC4D/3D4E5F60); ';
  select count(*) into n from seed_receipts where lot_id = l1 and handed_by is null; r := r || 'old_style_still_saves=' || n || ' (1); ';

  execute 'set local role anon';
  select count(*), max(q.company || '/' || q.seed_kg || '/' || q.crop || '/' || q.lot_code) into n, t from receipt_check('r-3f2a9-1bc4d', ' 3d4e5f60 ') q;
  r := r || 'anyone_checks=' || n || ' ' || t || ' (1 Demo Seeds/19.80/tomato/T26-0001); ';
  select count(*) into n from receipt_check('R-3F2A9-1BC4D', '00000000'); r := r || 'wrong_code=' || n || ' (0); ';
  select count(*) into n from receipt_check('R-3F2A9-1BC4D', ''); r := r || 'no_code=' || n || ' (0); ';
  begin select count(*) into n from seed_receipts; r := r || 'anon_reads_table=' || n || ' (0 or blocked); '; exception when others then r := r || 'anon_reads_table=blocked (0 or blocked); '; end;
  begin select count(*) into n from receipt_list(); r := r || 'anon_lists=ALLOWED (blocked); '; exception when others then r := r || 'anon_lists=blocked (blocked); '; end;
  execute 'reset role';

  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select count(*), max(q.handed_name || '/' || q.grower || '/' || q.officer || '/' || q.company) into n, t from receipt_list() q;
  r := r || 'admin_lists=' || n || ' ' || t || ' (2 S. Murugan/G/o1@x.test/Demo Seeds); ';
  perform set_config('request.jwt.claims', json_build_object('sub',x1,'role','authenticated')::text, true);
  select count(*) into n from receipt_list(); r := r || 'other_company_lists=' || n || ' (0); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
