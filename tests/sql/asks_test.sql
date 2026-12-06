-- Test for migration 0037: notes from the office to an officer (rule R20).
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); o2 uuid := gen_random_uuid(); r text := ''; n int; t text;
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); l1 uuid := gen_random_uuid(); k uuid; k2 uuid;
begin
  insert into companies(id,name) values (c,'Demo Seeds');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(o2,'o2@x.test');
  insert into profiles(id,company_id,email,role,status,first_name,last_name) values (a1,c,'a1@x.test','admin','active','Asha','Rao'),(o1,c,'o1@x.test','officer','active','Ravi','Kumar'),(o2,c,'o2@x.test','officer','active','Meena','Patil');
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','TH-101');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (g,c,'S. Murugan','V','D','TN',true,o1);
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (p,c,g,'P1',11,77,3,'Red','Borewell',o1);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by) values (l1,c,p,h,'T26-0001','Rabi',2026,f,m,10,5,1,o1);
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  insert into asks(company_id,lot_id,officer_id,text,created_by) values (c,l1,o1,'Recheck purity on the north rows.',a1) returning id into k;
  insert into asks(company_id,lot_id,officer_id,text,created_by) values (c,l1,o1,'Send two photos of the fruit.',a1) returning id into k2;
  begin insert into asks(company_id,lot_id,officer_id,text,created_by) values (c,l1,a1,'To an admin',a1); r := r || 'to_non_officer=ALLOWED (blocked); '; exception when others then r := r || 'to_non_officer=blocked (blocked); '; end;
  begin insert into asks(company_id,lot_id,officer_id,text,created_by) values (c,l1,o1,'ok',a1); r := r || 'two_letter_note=ALLOWED (blocked); '; exception when others then r := r || 'two_letter_note=blocked (blocked); '; end;
  update asks set created_at = now() - interval '30 hours' where id = k;
  perform set_config('request.jwt.claims', json_build_object('sub',o2,'role','authenticated')::text, true);
  select count(*) into n from asks; r := r || 'other_officer_sees=' || n || ' (0); ';
  begin insert into asks(company_id,lot_id,officer_id,text,created_by) values (c,l1,o1,'Officer sending',o2); r := r || 'officer_sends=ALLOWED (blocked); '; exception when others then r := r || 'officer_sends=blocked (blocked); '; end;
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  select count(*) into n from asks; r := r || 'officer_sees_own=' || n || ' (2); ';
  update asks set seen_at = now() where id = k; get diagnostics n = row_count; r := r || 'officer_taps_away=' || n || ' (1); ';
  begin update asks set text = 'Changed by officer' where id = k; r := r || 'officer_edits_note=ALLOWED (blocked); '; exception when others then r := r || 'officer_edits_note=blocked (blocked); '; end;
  begin update asks set done_at = now() where id = k2; r := r || 'done_without_reply=ALLOWED (blocked); '; exception when others then r := r || 'done_without_reply=blocked (blocked); '; end;
  update asks set done_at = now(), reply = 'Photos sent with the visit.' where id = k2;
  select (seen_at is not null)::text into t from asks where id = k2; r := r || 'done_counts_as_seen=' || t || ' (true); ';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  select count(*) into n from asks_overdue(); r := r || 'overdue=' || n || ' (1); ';
  select q.officer || '/' || q.lot_code || '/' || q.hours_waiting || '/' || q.seen into t from asks_overdue() q; r := r || 'overdue_row=' || t || ' (Ravi Kumar/T26-0001/30/true); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
