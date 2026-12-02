-- Help questions and website messages. Run in the SQL editor. It rolls itself back.
-- Expect: anon_faqs=<shown count> anon_insert_faq=blocked anon_update_rows=0 anon_sa_faqs=blocked anon_send=ok
--         bad_kind=blocked anon_read_msgs=0 user_save=blocked user_mark=blocked sa_sees=<shown+1> after_publish=1
--         done_forced_false=true marked_done=true cap_hit_after=29_more
do $$
declare u1 uuid := gen_random_uuid(); sa uuid; r text := ''; n int; v uuid; ok boolean; i int;
begin
  select u.id into sa from auth.users u join platform_admins pa on lower(u.email)=pa.email limit 1;
  insert into auth.users(id) values (u1);
  execute 'set local role anon';
  perform set_config('request.jwt.claims', '{"role":"anon"}', true);
  select count(*) into n from faqs; r := r || ' anon_faqs=' || n;
  begin insert into faqs(section,question,answer) values ('x','y','z'); r := r || ' anon_insert_faq=ALLOWED(BAD)';
  exception when others then r := r || ' anon_insert_faq=blocked'; end;
  begin update faqs set answer='hacked'; get diagnostics n = row_count; r := r || ' anon_update_rows=' || n;
  exception when others then r := r || ' anon_update=blocked'; end;
  begin perform sa_faqs(); r := r || ' anon_sa_faqs=ALLOWED(BAD)'; exception when others then r := r || ' anon_sa_faqs=blocked'; end;
  insert into pilot_requests(name,company,email,message,kind,done) values ('A','Co','a@x.test','How?','question',true);
  r := r || ' anon_send=ok';
  begin insert into pilot_requests(name,company,email,kind) values ('A','Co','a@x.test','bogus'); r := r || ' bad_kind=ALLOWED(BAD)';
  exception when others then r := r || ' bad_kind=blocked'; end;
  begin select count(*) into n from pilot_requests; r := r || ' anon_read_msgs=' || n;
  exception when others then r := r || ' anon_read_msgs=blocked'; end;
  execute 'reset role'; execute 'set local role authenticated';
  perform set_config('request.jwt.claims', json_build_object('sub',u1,'role','authenticated')::text, true);
  begin perform sa_save_faq(null,'S','Q','A',1,true); r := r || ' user_save=ALLOWED(BAD)'; exception when others then r := r || ' user_save=blocked'; end;
  begin perform sa_mark_request(gen_random_uuid(), true); r := r || ' user_mark=ALLOWED(BAD)'; exception when others then r := r || ' user_mark=blocked'; end;
  perform set_config('request.jwt.claims', json_build_object('sub',sa,'role','authenticated')::text, true);
  v := sa_save_faq(null,'Test','Hidden q','Hidden a',9,false);
  select count(*) into n from sa_faqs(); r := r || ' sa_sees=' || n;
  perform sa_save_faq(v,'Test','Shown q','Shown a',9,true);
  select count(*) into n from faqs where question='Shown q'; r := r || ' after_publish=' || n;
  select done into ok from sa_pilot_requests() where email='a@x.test' limit 1; r := r || ' done_forced_false=' || (not ok);
  perform sa_mark_request((select id from sa_pilot_requests() where email='a@x.test' limit 1), true);
  select done into ok from sa_pilot_requests() where email='a@x.test' limit 1; r := r || ' marked_done=' || ok;
  execute 'reset role'; execute 'set local role anon';
  perform set_config('request.jwt.claims', '{"role":"anon"}', true);
  i := 0;
  begin
    loop i := i + 1; exit when i > 40;
      insert into pilot_requests(name,company,email,kind) values ('B','Co','b@x.test','feature');
    end loop;
    r := r || ' cap=NONE(BAD)';
  exception when others then r := r || ' cap_hit_after=' || (i - 1) || '_more'; end;
  execute 'reset role';
  raise exception 'RESULTS (rolled back) %', r;
end $$;
