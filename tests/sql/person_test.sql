-- Test for migration 0034: first name, last name and employee ID on invites and people.
-- Run in the SQL editor. It rolls itself back. Each check prints actual (expected).
do $$
declare c uuid := gen_random_uuid(); a1 uuid := gen_random_uuid(); n1 uuid := gen_random_uuid(); r text := ''; t text; inv uuid;
begin
  insert into companies(id,name) values (c,'Demo Seeds');
  insert into auth.users(id,email) values (a1,'a1@x.test'),(n1,'ravi@x.test');
  insert into profiles(id,company_id,email,role,status) values (a1,c,'a1@x.test','admin','active');
  execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',a1,'role','authenticated')::text, true);
  begin perform invite_person('ravi@x.test','officer','Ravi','','E-104'); r := r || 'no_last_name=ALLOWED (blocked); '; exception when others then r := r || 'no_last_name=blocked (blocked); '; end;
  begin perform invite_person('ravi@x.test','officer','Ravi','Kumar',''); r := r || 'no_emp_id=ALLOWED (blocked); '; exception when others then r := r || 'no_emp_id=blocked (blocked); '; end;
  inv := invite_person(' Ravi@X.test ','officer',' Ravi ','Kumar','E-104');
  select first_name || '|' || last_name || '|' || employee_id || '|' || email into t from invites where id = inv; r := r || 'invite=' || t || ' (Ravi|Kumar|E-104|ravi@x.test); ';
  begin perform invite_person('other@x.test','officer','Other','Person','e-104'); r := r || 'same_emp_id=ALLOWED (blocked); '; exception when others then r := r || 'same_emp_id=blocked (blocked); '; end;
  perform set_person(a1,'Asha','Rao','A-001'); select first_name || ' ' || last_name || ' ' || employee_id into t from profiles where id = a1; r := r || 'admin_fills_own=' || t || ' (Asha Rao A-001); ';
  perform set_config('request.jwt.claims', json_build_object('sub',n1,'role','authenticated')::text, true);
  r := r || 'accept=' || accept_invite() || ' (officer); ';
  select q.first_name || ' ' || q.last_name || ' ' || q.employee_id || ' ' || q.email || ' ' || q.company into t from my_identity() q; r := r || 'phone_sees=' || t || ' (Ravi Kumar E-104 ravi@x.test Demo Seeds); ';
  begin perform set_person(n1,'Fake','Name','X'); r := r || 'officer_renames_self=ALLOWED (blocked); '; exception when others then r := r || 'officer_renames_self=blocked (blocked); '; end;
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
