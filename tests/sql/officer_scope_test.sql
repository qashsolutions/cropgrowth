-- Test for migrations 0035 and 0036: a field officer reads only what they recorded, what sits under their own
-- growers, and what the admin set up for them. Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); o2 uuid := gen_random_uuid(); r text := ''; n int; j jsonb;
  g1 uuid := gen_random_uuid(); g2 uuid := gen_random_uuid(); t1 uuid := gen_random_uuid(); t2 uuid := gen_random_uuid(); h uuid := gen_random_uuid();
  og1 uuid := gen_random_uuid(); og2 uuid := gen_random_uuid(); og3 uuid := gen_random_uuid(); og4 uuid := gen_random_uuid();
begin
  insert into companies(id,name) values (c,'Demo Seeds');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(o2,'o2@x.test');
  insert into territories(id,company_id,state,cluster) values (t1,c,'TN','Hosur'),(t2,c,'KA','Kolar');
  insert into profiles(id,company_id,email,role,status,territory_id) values (a1,c,'a1@x.test','admin','active',null),(o1,c,'o1@x.test','officer','active',t1),(o2,c,'o2@x.test','officer','active',t2);
  insert into organisers(id,company_id,code,name,village,district,state,created_by) values
    (og1,c,'001','Linked to my grower','V','D','KA',a1),(og2,c,'002','I added','V','D','AP',o1),(og3,c,'003','In my territory','V','D','TN',a1),(og4,c,'004','Elsewhere','V','D','AP',a1);
  insert into growers(id,company_id,name,village,district,state,consent,created_by,organiser_id) values (g1,c,'Mine','V','D','TN',true,o1,og1),(g2,c,'Theirs','V','D','TN',true,o2,og4);
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','TH-101');
  insert into parent_lots(company_id,hybrid_id,kind,lot_number,quantity_g) values (c,h,'female','F1',5000),(c,h,'male','M1',2000);
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  select count(*) into n from profiles; r := r || 'officer_profiles=' || n || ' (1); ';
  select count(*) into n from growers; r := r || 'officer_growers=' || n || ' (1); ';
  select count(*) into n from companies; r := r || 'officer_company_row=' || n || ' (0); ';
  select count(*) into n from my_brand(); r := r || 'officer_brand=' || n || ' (1); ';
  select count(*) into n from parent_lots; r := r || 'officer_parent_stock=' || n || ' (0); ';
  select count(*) into n from my_parent_lots(); r := r || 'officer_parent_lot_numbers=' || n || ' (2); ';
  r := r || 'officer_organisers=' || coalesce((select string_agg(name, ',' order by code) from organisers), '') || ' (Linked to my grower,I added,In my territory); ';
  select count(*) into n from territories; r := r || 'officer_territories=' || n || ' (1); ';
  select count(*) into n from rules; r := r || 'officer_rules=' || n || ' (0); ';
  select count(*) into n from hybrids; r := r || 'officer_hybrids=' || n || ' (1); ';
  j := my_access(); r := r || 'officer_access_has_seats=' || (j ? 'officer_seats') || ' (false); officer_access_has_dates=' || (j ? 'paid_until') || ' (true); ';
  r := r || 'my_company_still_works=' || (my_company() = c) || ' (true); ';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select count(*) into n from profiles; r := r || 'admin_profiles=' || n || ' (3); ';
  select count(*) into n from companies; r := r || 'admin_company_row=' || n || ' (1); ';
  select count(*) into n from organisers; r := r || 'admin_organisers=' || n || ' (4); ';
  select count(*) into n from parent_lots; r := r || 'admin_parent_stock=' || n || ' (2); ';
  j := my_access(); r := r || 'admin_access_has_seats=' || (j ? 'officer_seats') || ' (true); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
