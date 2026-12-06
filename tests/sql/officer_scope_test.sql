-- Test for migration 0035 and the officer read rules: an officer sees their own profile and their own growers only.
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); o2 uuid := gen_random_uuid(); r text := ''; n int;
  g1 uuid := gen_random_uuid(); g2 uuid := gen_random_uuid();
begin
  insert into companies(id,name) values (c,'Demo Seeds');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(o2,'o2@x.test');
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active'),(o1,c,'o1@x.test','officer','active'),(o2,c,'o2@x.test','officer','active');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (g1,c,'Mine','V','D','TN',true,o1),(g2,c,'Theirs','V','D','TN',true,o2);
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  select count(*) into n from profiles; r := r || 'officer_sees_profiles=' || n || ' (1); ';
  select count(*) into n from growers; r := r || 'officer_sees_growers=' || n || ' (1); ';
  r := r || 'my_company_still_works=' || (my_company() = c) || ' (true); ';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select count(*) into n from profiles; r := r || 'admin_sees_profiles=' || n || ' (3); ';
  select count(*) into n from growers; r := r || 'admin_sees_growers=' || n || ' (2); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
