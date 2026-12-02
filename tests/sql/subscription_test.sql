-- Test for migration 0022: plans and quotas, trial, grace period (R16), reminders (R17),
-- storage quota, plan-based daily limits, and the shared projection functions.
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); c2 uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid(); sa uuid := gen_random_uuid();
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); l1 uuid := gen_random_uuid();
  r text := ''; n int; j jsonb; x record; t date := india_today();
begin
  insert into companies(id,name,plan,trial_ends_on) values (c,'A','starter','2026-12-30'),(c2,'B','pilot','2020-01-01');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(x1,'x1@x.test'),(sa,'sa@x.test');
  insert into platform_admins(email) values ('sa@x.test');
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active'),(o1,c,'o1@x.test','officer','active'),(x1,c2,'x1@x.test','admin','active');
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','H1');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (g,c,'G','V','D','TN',true,o1);
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by,boundary) values (p,c,g,'P1',11,77,3,'Red','Borewell',o1,'[[11.000,77.000],[11.000,77.001],[11.001,77.001],[11.001,77.000]]');
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,expected_yield_kg,day0,created_by) values (l1,c,p,h,'T26-0001','Rabi',2026,f,m,120,5,1,24,t - 40,o1);
  insert into past_results(company_id,season,year,crop,hybrid,expected_kg,received_kg,created_by) select c,'Rabi',2025,'tomato','H1',10,8,a1 from generate_series(1,3);

  -- R16: business days and the state on a given day.
  r := r || 'bd_fri=' || add_business_days('2027-01-01',10) || ' (2027-01-15); bd_wed=' || add_business_days('2026-12-30',10) || ' (2027-01-13); bd_zero=' || add_business_days('2027-01-01',0) || ' (2027-01-01); ';
  r := r || 'trial=' || access_state_on(c,'2026-12-30') || ',' || access_state_on(c,'2026-12-31') || ',' || access_state_on(c,'2027-01-13') || ',' || access_state_on(c,'2027-01-14') || ' (trial,grace,grace,trial_ended); ';
  update companies set paid_until = '2027-01-01' where id = c;
  r := r || 'paid=' || access_state_on(c,'2027-01-01') || ',' || access_state_on(c,'2027-01-02') || ',' || access_state_on(c,'2027-01-15') || ',' || access_state_on(c,'2027-01-16') || ' (active,grace,grace,plan_ended); ';
  r := r || 'pilot_never_ends=' || access_state_on(c2,'2030-01-01') || ' (active); ';
  update companies set suspended = true where id = c;  r := r || 'suspended=' || access_state_on(c,'2027-01-01') || ' (suspended); ';
  update companies set suspended = false where id = c;

  -- R17: reminders on day 1, 3, 5 ... of the grace period, to admins only, once.
  r := r || 'remind=' || queue_reminders('2027-01-01') || ',' || queue_reminders('2027-01-02') || ',' || queue_reminders('2027-01-02') || ',' || queue_reminders('2027-01-03') || ',' || queue_reminders('2027-01-04') || ',' || queue_reminders('2027-01-14') || ',' || queue_reminders('2027-01-16') || ' (0,1,0,0,1,1,0); ';
  select r || 'remind_to=' || string_agg(distinct to_email, ',') || ' (a1@x.test); ' into r from email_outbox where company_id = c;
  select r || 'remind_text=' || (body like '%ended on 1 Jan 2027%' and body like '%until 15 Jan 2027%' and subject = 'Your Cropgrowth plan has ended') || ' (true); ' into r from email_outbox where company_id = c limit 1;

  -- Access today: in trial, in grace, and after the grace period.
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  execute 'reset role'; update companies set paid_until = null, trial_ends_on = t + 5 where id = c; execute 'set local role authenticated';
  j := my_access(); select count(*) into n from hybrids;
  r := r || 'in_trial=' || (j->>'state') || ' ' || (j->>'days_left') || ' rows ' || n || ' seats ' || (j->>'officers_used') || '/' || (j->>'officer_seats') || ' ' || (j->>'storage_gb') || 'GB (trial 5 rows 1 seats 1/10 25GB); ';
  execute 'reset role'; update companies set trial_ends_on = t - 1 where id = c; execute 'set local role authenticated';
  j := my_access(); select count(*) into n from hybrids;
  r := r || 'in_grace=' || (j->>'state') || ' rows ' || n || ' until ' || ((j->>'grace_ends_on')::date = add_business_days(t - 1, 10)) || ' (grace rows 1 until true); ';
  execute 'reset role'; update companies set trial_ends_on = t - 40 where id = c; execute 'set local role authenticated';
  j := my_access(); select count(*) into n from hybrids;
  r := r || 'ended=' || (j->>'state') || ' rows ' || n || ' company ' || coalesce(my_company()::text,'null') || ' (trial_ended rows 0 company null); ';
  begin insert into hybrids(company_id,crop,name) values (c,'okra','H9'); r := r || 'ended_write=ALLOWED (blocked); '; exception when others then r := r || 'ended_write=blocked (blocked); '; end;
  begin perform invite_user('new@x.test','officer'); r := r || 'ended_invite=ALLOWED (blocked); '; exception when others then r := r || 'ended_invite=blocked (blocked); '; end;
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  select count(*) into n from lots; r := r || 'ended_officer_lots=' || n || ' state ' || (my_access()->>'state') || ' (0 state trial_ended); ';
  begin perform sa_set_plan(c,'growth',t,t + 365); r := r || 'officer_sets_plan=ALLOWED (blocked); '; exception when others then r := r || 'officer_sets_plan=blocked (blocked); '; end;

  -- The product owner records a payment and a plan change. Seats follow the plan.
  perform set_config('request.jwt.claims', json_build_object('sub',sa,'role','authenticated')::text, true);
  perform sa_set_plan(c,'seasonal',t - 40,t + 100);
  select r || 'paid_up=' || s.state || ' ' || s.plan || ' (active seasonal); ' into r from sa_subscriptions() s where s.id = c;
  begin perform sa_set_plan(c,'gold',t,null); r := r || 'unknown_plan=ALLOWED (blocked); '; exception when others then r := r || 'unknown_plan=blocked (blocked); '; end;
  execute 'reset role';
  select r || 'seats_follow_plan=' || officer_seat_limit || '/' || admin_seat_limit || ' (3/1); ' into r from companies where id = c;
  begin update companies set plan = 'gold' where id = c; r := r || 'plan_fk=ALLOWED (blocked); '; exception when others then r := r || 'plan_fk=blocked (blocked); '; end;

  -- Projection through the old and the new function; stage and area come from SQL.
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select * into x from lot_outlook() where id = l1;
  r := r || 'outlook=' || x.projected_kg || ' ' || x.basis || ' ' || x.stage || ' ' || x.walked_area || ' ' || x.area_unit || ' (19.2 history crossing 3.00 acre); ';
  select r || 'old_name=' || lp.projected_kg || ' ' || lp.basis || ' (19.2 history); ' into r from lot_projection() lp where lp.id = l1;
  select r || 'ratio=' || cr.records || ' ' || round(cr.ratio, 2) || ' (3 0.80); ' into r from crop_ratios() cr where cr.crop = 'tomato';

  -- Daily limit and photo limit come from the plan.
  execute 'reset role'; update plans set visits_per_day = 1, photos_per_visit = 1 where key = 'seasonal';
  insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,stage,crop_condition) values (gen_random_uuid(),c,l1,o1,now(),11,77,'crossing','good');
  begin insert into visits(id,company_id,lot_id,officer_id,visited_at,lat,lng,stage,crop_condition) values (gen_random_uuid(),c,l1,o1,now(),11,77,'crossing','good'); r := r || 'plan_visit_limit=ALLOWED (blocked); '; exception when others then r := r || 'plan_visit_limit=blocked (blocked); '; end;

  -- Storage: 5 GB on Seasonal. Under it uploads pass the quota rule; over it they do not.
  insert into storage.objects(bucket_id,name,metadata) values ('visit-photos', c::text || '/v1/a.jpg', '{"size": 1048576}');
  update company_usage set counted_at = 'epoch' where company_id = c;      -- the count is kept for 10 minutes; start fresh
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  r := r || 'room=' || storage_has_room() || ' used ' || (my_access()->>'storage_bytes') || ' (true used 1048576); ';
  begin insert into storage.objects(bucket_id,name,owner) values ('visit-photos', c::text || '/v1/ok.jpg', o1); r := r || 'upload_with_room=ok (ok); '; exception when others then r := r || 'upload_with_room=FAILED ' || sqlerrm || ' (ok); '; end;
  execute 'reset role';
  insert into storage.objects(bucket_id,name,metadata) values ('visit-photos', c::text || '/v1/b.jpg', '{"size": 6442450944}');
  update company_usage set counted_at = 'epoch' where company_id = c;      -- as if 10 minutes had passed
  execute 'set local role authenticated';
  r := r || 'full=' || storage_has_room() || ' ' || (my_access()->>'storage_full') || ' (false true); ';
  begin insert into storage.objects(bucket_id,name,owner) values ('visit-photos', c::text || '/v1/c.jpg', o1); r := r || 'upload_when_full=ALLOWED (blocked); '; exception when others then r := r || 'upload_when_full=blocked (blocked); '; end;
  perform set_config('request.jwt.claims', json_build_object('sub',x1,'role','authenticated')::text, true);
  select count(*) into n from company_usage where company_id = c; r := r || 'other_company_usage=' || n || ' (0); ';
  select count(*) into n from email_outbox; r := r || 'outbox_hidden=' || n || ' (0); ';
  begin perform sa_outbox(); r := r || 'admin_reads_outbox=ALLOWED (blocked); '; exception when others then r := r || 'admin_reads_outbox=blocked (blocked); '; end;
  execute 'reset role';
  execute 'set local role anon';
  select count(*) into n from plans where public; r := r || 'public_price_list=' || n || ' (4); ';
  begin perform my_access(); r := r || 'anon_access=ALLOWED (blocked); '; exception when others then r := r || 'anon_access=blocked (blocked); '; end;
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
