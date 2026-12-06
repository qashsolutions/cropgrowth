-- Test for migrations 0029 and 0030: the company's quality checks, what each level means, the weighted picking score
-- and the remark a Fair or Poor rating needs (rule R18).
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); c2 uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid();
  h uuid := gen_random_uuid(); f uuid := gen_random_uuid(); m uuid := gen_random_uuid(); g uuid := gen_random_uuid(); p uuid := gen_random_uuid(); l1 uuid := gen_random_uuid();
  r text := ''; n int; j jsonb; jn jsonb; other uuid; s numeric; t text;
begin
  insert into companies(id,name) values (c,'A'),(c2,'B');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(x1,'x1@x.test');
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active'),(o1,c,'o1@x.test','officer','active'),(x1,c2,'x1@x.test','admin','active');
  insert into hybrids(id,company_id,crop,name) values (h,c,'tomato','TH-101');
  insert into parent_lots(id,company_id,hybrid_id,kind,lot_number) values (f,c,h,'female','F1'),(m,c,h,'male','M1');
  insert into growers(id,company_id,name,village,district,state,consent,created_by) values (g,c,'G','V','D','TN',true,o1);
  insert into plots(id,company_id,grower_id,name,pin_lat,pin_lng,area,soil,irrigation,created_by) values (p,c,g,'P1',11,77,3,'Red','Borewell',o1);
  insert into lots(id,company_id,plot_id,hybrid_id,lot_code,season,year,female_parent_lot_id,male_parent_lot_id,female_seed_g,male_seed_g,contracted_area,created_by) values (l1,c,p,h,'T26-0001','Rabi',2026,f,m,10,5,1,o1);
  select count(*), count(*) filter (where active) into n, s from quality_checks where company_id = c;
  r := r || 'new_company_gets=' || n || ' on ' || s || ' (5 on 4); ';
  select count(*) into n from quality_checks where company_id = c and good_text is not null and fair_text is not null and poor_text is not null and note_hint is not null and hint is not null;
  select fair_text into t from quality_checks where company_id = c and key = 'purity';
  r := r || 'meanings_seeded=' || n || ' (5); purity_fair=' || t || ' (A few off-types or untagged fruit.); ';

  -- R18 worked example: weights 30, 30, 20, 10, 10 and Good, Fair, Good, Poor, Good give 75.
  update quality_checks set weight = case key when 'maturity' then 30 when 'purity' then 30 when 'disease' then 20 else 10 end where company_id = c;
  select jsonb_object_agg(id::text, case key when 'purity' then 'Fair' when 'ripening' then 'Poor' else 'Good' end) into j from quality_checks where company_id = c;
  select jsonb_object_agg(id::text, case key when 'purity' then 'Six untagged fruit' else 'North rows ripen late' end) into jn from quality_checks where company_id = c and key in ('purity','ripening');
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,checks) values (gen_random_uuid(),c,l1,1,current_date,85,true,o1,j); r := r || 'fair_poor_no_remark=ALLOWED (blocked); '; exception when others then r := r || 'fair_poor_no_remark=blocked (blocked); '; end;
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,checks,check_notes) values (gen_random_uuid(),c,l1,1,current_date,85,true,o1,j,jn - (select id::text from quality_checks where company_id = c and key = 'ripening')); r := r || 'one_remark_missing=ALLOWED (blocked); '; exception when others then r := r || 'one_remark_missing=blocked (blocked); '; end;
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,checks,check_notes) values (gen_random_uuid(),c,l1,1,current_date,85,true,o1,j,jn || jsonb_build_object((select id::text from quality_checks where company_id = c and key = 'purity'),' x ')); r := r || 'two_letter_remark=ALLOWED (blocked); '; exception when others then r := r || 'two_letter_remark=blocked (blocked); '; end;
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,check_notes) values (gen_random_uuid(),c,l1,1,current_date,85,true,o1,jn); r := r || 'remark_without_rating=ALLOWED (blocked); '; exception when others then r := r || 'remark_without_rating=blocked (blocked); '; end;
  insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,checks,check_notes,remarks) values (gen_random_uuid(),c,l1,1,current_date,85,true,o1,j,jn,'Rain last night');
  begin update pickings set check_notes = null where lot_id = l1 and picking_no = 1; r := r || 'remark_wiped_later=ALLOWED (blocked); '; exception when others then r := r || 'remark_wiped_later=blocked (blocked); '; end;
  select quality_score into s from pickings where lot_id = l1 and picking_no = 1; r := r || 'score=' || s || ' (75.0); ';
  select jsonb_object_agg(id::text, 'Good') into j from quality_checks where company_id = c and key in ('maturity','purity');
  r := r || 'two_rated=' || quality_score(c, j) || ' (100.0); none=' || coalesce(quality_score(c, '{}')::text, 'null') || ' (null); ';
  insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by) values (gen_random_uuid(),c,l1,2,current_date,10,true,o1);
  select r || 'no_checks_still_saves=' || coalesce(quality_score::text,'null') || ' (null); ' into r from pickings where lot_id = l1 and picking_no = 2;
  select id into other from quality_checks where company_id = c2 limit 1;
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,checks) values (gen_random_uuid(),c,l1,3,current_date,10,true,o1,jsonb_build_object(other::text,'Good')); r := r || 'other_company_check=ALLOWED (blocked); '; exception when others then r := r || 'other_company_check=blocked (blocked); '; end;
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,checks) values (gen_random_uuid(),c,l1,3,current_date,10,true,o1,jsonb_build_object((select id::text from quality_checks where company_id = c limit 1),'Excellent')); r := r || 'bad_rating=ALLOWED (blocked); '; exception when others then r := r || 'bad_rating=blocked (blocked); '; end;
  begin insert into pickings(id,company_id,lot_id,picking_no,picked_on,fruit_kg,tagged_only,created_by,checks) values (gen_random_uuid(),c,l1,3,current_date,10,true,o1,'["Good"]'); r := r || 'not_an_object=ALLOWED (blocked); '; exception when others then r := r || 'not_an_object=blocked (blocked); '; end;

  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  update quality_checks set sort = 9, weight = 40, active = true where company_id = c and key = 'soundness'; get diagnostics n = row_count; r := r || 'admin_reorders=' || n || ' (1); ';
  insert into quality_checks(company_id,label,hint,sort,weight) values (c,'Seed colour','Our own check',6,10),(c,'Bag labels','Each bag has the lot ID',7,10);
  begin insert into quality_checks(company_id,label,sort,weight) values (c,'Third custom',8,10); r := r || 'third_custom=ALLOWED (blocked); '; exception when others then r := r || 'third_custom=blocked (blocked); '; end;
  begin insert into quality_checks(company_id,key,label,sort,weight) values (c,'maturity','Fake built-in',8,10); r := r || 'fake_builtin=ALLOWED (blocked); '; exception when others then r := r || 'fake_builtin=blocked (blocked); '; end;
  begin update quality_checks set weight = 101 where company_id = c and key = 'maturity'; r := r || 'weight_101=ALLOWED (blocked); '; exception when others then r := r || 'weight_101=blocked (blocked); '; end;
  begin update quality_checks set label = 'x' where company_id = c and key = 'maturity'; r := r || 'one_letter_label=ALLOWED (blocked); '; exception when others then r := r || 'one_letter_label=blocked (blocked); '; end;
  begin insert into quality_checks(company_id,label,sort,weight) values (c2,'Into B',8,10); r := r || 'into_other_company=ALLOWED (blocked); '; exception when others then r := r || 'into_other_company=blocked (blocked); '; end;
  select count(*) into n from pg_policies where schemaname = 'public' and tablename = 'quality_checks' and cmd in ('DELETE', 'ALL');
  r := r || 'delete_policies=' || n || ' (0); ';      -- checks are switched off, never deleted: with no policy, row-level security refuses
  update quality_checks set fair_text = 'Up to five off-type plants.' where company_id = c and key = 'purity'; get diagnostics n = row_count; r := r || 'admin_rewrites_meaning=' || n || ' (1); ';
  select count(*), max(q.check_notes->>(select id::text from quality_checks where company_id = c and key = 'purity')) into n, t from picking_quality() q where q.checks is not null;
  r := r || 'office_sees_rated_pickings=' || n || ' (1); with_remark=' || t || ' (Six untagged fruit); ';
  select q.grower || '/' || q.crop || '/' || q.quality_score into t from picking_quality() q where q.picking_no = 1; r := r || 'row=' || t || ' (G/tomato/75.0); ';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  select count(*) into n from quality_checks; r := r || 'officer_reads=' || n || ' (7); ';
  update quality_checks set weight = 1 where company_id = c; get diagnostics n = row_count; r := r || 'officer_changes=' || n || ' (0); ';
  begin insert into quality_checks(company_id,label,sort,weight) values (c,'Officer check',9,10); r := r || 'officer_adds=ALLOWED (blocked); '; exception when others then r := r || 'officer_adds=blocked (blocked); '; end;
  perform set_config('request.jwt.claims', json_build_object('sub',x1,'role','authenticated')::text, true);
  select count(*) into n from quality_checks; r := r || 'other_company_sees_own=' || n || ' (5); ';
  select count(*) into n from picking_quality(); r := r || 'other_company_sees_pickings=' || n || ' (0); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
