-- Negative test for organisers, codes, plots and lots (migrations 0016 and 0018).
-- Run in the SQL editor. It rolls itself back.
-- Expect good_path=ok and every other line blocked. Nothing may say ALLOWED(BAD).
-- Note: any error counts as blocked, so if good_path fails, fix that first.
-- It covers:
--   a grower linked to another company's organiser; oversized address, village and name;
--   a boundary that is not a list, has 50,000 points, or has corners off the earth;
--   a photo path in another company's folder; a GPS pin off the earth;
--   a lot with another company's hybrid or parent lot, a parent lot of a different hybrid,
--   male and female swapped, an oversized or scripted lot ID, year 1800, more area than the plot.
do $$
declare c uuid := gen_random_uuid(); c2 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid();
  og uuid := gen_random_uuid(); og2 uuid := gen_random_uuid(); g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); h uuid := gen_random_uuid(); h2 uuid := gen_random_uuid(); hb uuid := gen_random_uuid();
  f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); f2 uuid := gen_random_uuid(); fb uuid := gen_random_uuid(); l uuid := gen_random_uuid();
  r text := '';
  lot text := 'insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by) values (gen_random_uuid(),$1,$2,$3,$4,''Rabi'',$5,$6,$7,10,5,$8,$9)';
  plot text := 'insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by,boundary,photo_path) values (gen_random_uuid(),$1,$2,$3,$4,77,1,''Red'',''Borewell'',$5,$6,$7)';
begin
  insert into companies(id,name) values (c,'A'),(c2,'B');
  insert into auth.users(id) values (o1),(x1);
  insert into profiles(id,company_id,email,role,status) values (o1,c,'o1@x.test','officer','active'),(x1,c2,'x1@x.test','officer','active');
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','H1'),(hb,c,'okra','H2'),(h2,c2,'tomato','Other');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1'),(fb,c,hb,'female','FB'),(f2,c2,h2,'female','XF');
  insert into organisers(id,company_id,code,name,village,district,state,created_by) values (og2,c2,'900','Other','V','D','KA',x1);
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  begin
    insert into organisers(id,company_id,code,name,village,district,state,address1,created_by) values (og,c,'015','Ravi','Gobi','Erode','TN','1 Main Rd',o1);
    insert into growers(id,company_id,name,village,district,state,consent,created_by,organiser_id,farmer_code) values (g,c,'G','V','D','TN',true,o1,og,'TS0042');
    insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by,photo_path,boundary) values (p,c,g,'P1',11,77,1.5,'Red','Borewell',o1,c::text || '/plot-' || p::text || '/farm.jpg','[[11,77],[11.001,77],[11.001,77.001]]');
    insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by) values (l,c,p,h,'0226TO1234015TS00421','Rabi',2026,f,m,10,5,1.5,o1);
    perform set_lot_day0(l, current_date - 10);
    r := r || ' good_path=ok';
  exception when others then r := r || ' good_path=FAILED:' || sqlerrm; end;
  begin insert into growers(id,company_id,name,village,district,state,consent,created_by,organiser_id) values (gen_random_uuid(),c,'G','V','D','TN',true,o1,og2); r := r || ' other_company_organiser=ALLOWED(BAD)'; exception when others then r := r || ' other_company_organiser=blocked'; end;
  begin insert into organisers(id,company_id,code,name,village,district,state,address1,created_by) values (gen_random_uuid(),c,'016','X','V','D','TN',repeat('x',200000),o1); r := r || ' huge_address=ALLOWED(BAD)'; exception when others then r := r || ' huge_address=blocked'; end;
  begin insert into growers(id,company_id,name,village,district,state,consent,created_by) values (gen_random_uuid(),c,repeat('n',100000),'V','D','TN',true,o1); r := r || ' grower_huge_name=ALLOWED(BAD)'; exception when others then r := r || ' grower_huge_name=blocked'; end;
  begin execute plot using c,g,'B1',11::float8,o1,'"not a list"'::jsonb,null::text; r := r || ' boundary_not_list=ALLOWED(BAD)'; exception when others then r := r || ' boundary_not_list=blocked'; end;
  begin execute plot using c,g,'B2',11::float8,o1,(select jsonb_agg(jsonb_build_array(11,77)) from generate_series(1,50000)),null::text; r := r || ' boundary_50000=ALLOWED(BAD)'; exception when others then r := r || ' boundary_50000=blocked'; end;
  begin execute plot using c,g,'B3',11::float8,o1,'[[999,999],[1,2],["a","b"]]'::jsonb,null::text; r := r || ' boundary_bad_points=ALLOWED(BAD)'; exception when others then r := r || ' boundary_bad_points=blocked'; end;
  begin execute plot using c,g,'B4',11::float8,o1,null::jsonb,c2::text || '/plot-x/farm.jpg'; r := r || ' photo_other_company=ALLOWED(BAD)'; exception when others then r := r || ' photo_other_company=blocked'; end;
  begin execute plot using c,g,'B5',999::float8,o1,null::jsonb,null::text; r := r || ' pin_off_earth=ALLOWED(BAD)'; exception when others then r := r || ' pin_off_earth=blocked'; end;
  begin execute lot using c,p,h2,'X1X',2026,f,m,1::numeric,o1; r := r || ' other_company_hybrid=ALLOWED(BAD)'; exception when others then r := r || ' other_company_hybrid=blocked'; end;
  begin execute lot using c,p,h,'X2X',2026,f2,m,1::numeric,o1; r := r || ' other_company_parent=ALLOWED(BAD)'; exception when others then r := r || ' other_company_parent=blocked'; end;
  begin execute lot using c,p,h,'X3X',2026,fb,m,1::numeric,o1; r := r || ' parent_of_other_hybrid=ALLOWED(BAD)'; exception when others then r := r || ' parent_of_other_hybrid=blocked'; end;
  begin execute lot using c,p,h,'X4X',2026,m,f,1::numeric,o1; r := r || ' male_female_swapped=ALLOWED(BAD)'; exception when others then r := r || ' male_female_swapped=blocked'; end;
  begin execute lot using c,p,h,repeat('Z',100000),2026,f,m,1::numeric,o1; r := r || ' huge_lot_code=ALLOWED(BAD)'; exception when others then r := r || ' huge_lot_code=blocked'; end;
  begin execute lot using c,p,h,'<script>alert(1)</script>',2026,f,m,1::numeric,o1; r := r || ' script_lot_code=ALLOWED(BAD)'; exception when others then r := r || ' script_lot_code=blocked'; end;
  begin execute lot using c,p,h,'X5X',1800,f,m,1::numeric,o1; r := r || ' year_1800=ALLOWED(BAD)'; exception when others then r := r || ' year_1800=blocked'; end;
  begin execute lot using c,p,h,'X6X',2026,f,m,999::numeric,o1; r := r || ' area_over_plot=ALLOWED(BAD)'; exception when others then r := r || ' area_over_plot=blocked'; end;
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
