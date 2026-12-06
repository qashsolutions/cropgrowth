-- Test for migration 0033: company logo and name, and the invited-only account check.
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); o1 uuid := gen_random_uuid(); x1 uuid := gen_random_uuid(); r text := ''; t text;
begin
  insert into companies(id,name) values (c,'Demo Seeds');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(o1,'o1@x.test'),(x1,'gone@x.test');
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active'),(o1,c,'o1@x.test','officer','active'),(x1,c,'gone@x.test','officer','revoked');
  insert into invites(company_id,email,role) values (c,'new@x.test','officer');
  r := r || 'invited=' || hook_only_invited('{"user":{"email":"New@X.test"}}') || ' ({}); ';
  r := r || 'member=' || hook_only_invited('{"user":{"email":"o1@x.test"}}') || ' ({}); ';
  r := r || 'stranger=' || coalesce(hook_only_invited('{"user":{"email":"who@x.test"}}')->'error'->>'http_code', 'allowed') || ' (403); ';
  r := r || 'resigned=' || coalesce(hook_only_invited('{"user":{"email":"gone@x.test"}}')->'error'->>'http_code', 'allowed') || ' (403); ';
  r := r || 'no_email=' || coalesce(hook_only_invited('{"user":{}}')->'error'->>'http_code', 'allowed') || ' (403); ';
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',o1,'role','authenticated')::text, true);
  begin perform set_company_logo(c::text || '/logo-1.png'); r := r || 'officer_sets_logo=ALLOWED (blocked); '; exception when others then r := r || 'officer_sets_logo=blocked (blocked); '; end;
  begin perform set_company_name('Hacked'); r := r || 'officer_renames=ALLOWED (blocked); '; exception when others then r := r || 'officer_renames=blocked (blocked); '; end;
  begin perform hook_only_invited('{}'); r := r || 'user_calls_hook=ALLOWED (blocked); '; exception when others then r := r || 'user_calls_hook=blocked (blocked); '; end;
  perform set_config('request.jwt.claims', json_build_object('sub',x1,'role','authenticated')::text, true);
  select count(*)::text into t from companies; r := r || 'resigned_reads_company=' || t || ' (0); ';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  begin perform set_company_logo(gen_random_uuid()::text || '/logo-1.png'); r := r || 'other_company_path=ALLOWED (blocked); '; exception when others then r := r || 'other_company_path=blocked (blocked); '; end;
  begin perform set_company_logo(c::text || '/evil.svg'); r := r || 'not_a_logo_file=ALLOWED (blocked); '; exception when others then r := r || 'not_a_logo_file=blocked (blocked); '; end;
  begin perform set_company_name('x'); r := r || 'one_letter_name=ALLOWED (blocked); '; exception when others then r := r || 'one_letter_name=blocked (blocked); '; end;
  perform set_company_logo(c::text || '/logo-1765000000000.png'); perform set_company_name('  Demo Seeds Pvt Ltd ');
  select name || '|' || right(logo_path, 22) into t from companies; r := r || 'admin_sets=' || t || ' (Demo Seeds Pvt Ltd|logo-1765000000000.png); ';
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
