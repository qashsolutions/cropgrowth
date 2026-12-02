'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { Subscriptions } from '@/components/Subscriptions';
import { loadPlans, type Plan } from '@/lib/plan';

type Company = {
  id: string; name: string; plan: string; officer_seat_limit: number; admin_seat_limit: number; suspended: boolean;
  officers_used: number; admins_used: number; open_flags: number; active_lots: number;
};
type Pilot = { id: string; name: string; company: string; email: string; officers: number | null; message: string | null; created_at: string; kind: string; done: boolean };
type Flag = { id: string; company: string; kind: string; message: string; created_at: string; resolved: boolean };

const ASK: Record<string, string> = { pilot: 'Pilot', question: 'Question', feature: 'Feature', trial: 'Free month' };
const KIND: Record<string, string> = { sharing: 'Sharing', off_site: 'Off site', device_changes: 'Phone changes', rule: 'Rule', workload: 'Workload' };

export default function Owner() {
  const [companies, setCompanies] = useState<Company[]>([]);
  const [flags, setFlags] = useState<Flag[]>([]);
  const [pilots, setPilots] = useState<Pilot[]>([]);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [officers, setOfficers] = useState(10);
  const [admins, setAdmins] = useState(1);
  const [plan, setPlan] = useState('starter');
  const [plans, setPlans] = useState<Plan[]>([]);
  useEffect(() => { loadPlans().then((r) => setPlans(r.plans)); }, []);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loaded, setLoaded] = useState(false);

  const load = useCallback(async () => {
    const db = supabase();
    const [c, f, r] = await Promise.all([db.rpc('sa_companies'), db.rpc('sa_flags'), db.rpc('sa_pilot_requests')]);
    const problem = c.error ?? f.error ?? r.error;
    if (problem) { setError(problem.message); return; }
    setCompanies((c.data as Company[]) ?? []); setFlags((f.data as Flag[]) ?? []); setPilots((r.data as Pilot[]) ?? []); setLoaded(true);
  }, []);

  useEffect(() => { load(); }, [load]);

  async function run(action: () => PromiseLike<{ error: { message: string } | null }>) {
    setBusy(true); setError(null);
    const { error: e } = await action();
    setBusy(false);
    if (e) setError(e.message);
    await load();
  }

  const db = supabase();
  const update = (c: Company, change: Partial<Company>) => {
    const n = { ...c, ...change };
    return run(() => db.rpc('sa_update_company', {
      p_company: n.id, p_officer_seats: n.officer_seat_limit, p_admin_seats: n.admin_seat_limit, p_plan: n.plan, p_suspended: n.suspended,
    }));
  };
  const edit = (id: string, change: Partial<Company>) =>
    setCompanies((list) => list.map((c) => (c.id === id ? { ...c, ...change } : c)));

  return (
    <>
      <h1>Companies</h1>
      {error && <span className="err"><Icon name="alert" />{error}</span>}

      <form className="card row" onSubmit={(e) => {
        e.preventDefault();
        run(() => db.rpc('sa_create_company', { p_name: name, p_admin_email: email, p_officer_seats: officers, p_admin_seats: admins, p_plan: plan }))
          .then(() => { setName(''); setEmail(''); });
      }}>
        <label style={{ flex: '2 1 200px' }}>Company name
          <input required value={name} onChange={(e) => setName(e.target.value)} />
        </label>
        <label style={{ flex: '2 1 220px' }}>First admin email
          <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        </label>
        <label style={{ flex: '1 1 110px' }}>Officer seats
          <input type="number" min={1} value={officers} onChange={(e) => setOfficers(Number(e.target.value))} />
        </label>
        <label style={{ flex: '1 1 110px' }}>Admin seats
          <input type="number" min={1} value={admins} onChange={(e) => setAdmins(Number(e.target.value))} />
        </label>
        <label style={{ flex: '1 1 130px' }}>Plan
          <select value={plan} onChange={(e) => {
            const p = plans.find((x) => x.key === e.target.value);
            setPlan(e.target.value); if (p) { setOfficers(p.officer_seats); setAdmins(p.admin_seats); }      // seats start from the plan
          }}>
            {plans.map((p) => <option key={p.key} value={p.key}>{p.label}</option>)}
          </select>
        </label>
        <button className="btn" disabled={busy}><Icon name="plus" />Add company</button>
        <span className="hint" style={{ flexBasis: '100%' }}>The admin signs in with that email.</span>
      </form>

      <div className="tablebox">
        <table>
          <thead><tr><th>Company</th><th>Plan</th><th>Officers</th><th>Admins</th><th>Lots</th><th>Flags</th><th>Status</th><th></th></tr></thead>
          <tbody>
            {companies.map((c) => (
              <tr key={c.id}>
                <td>{c.name}</td>
                <td>{plans.find((p) => p.key === c.plan)?.label ?? c.plan}</td>
                <td>{c.officers_used} of <input type="number" min={1} aria-label={`${c.name} officer seats`} style={{ width: 76, height: 40 }}
                  value={c.officer_seat_limit} onChange={(e) => edit(c.id, { officer_seat_limit: Number(e.target.value) })} /></td>
                <td>{c.admins_used} of <input type="number" min={1} aria-label={`${c.name} admin seats`} style={{ width: 64, height: 40 }}
                  value={c.admin_seat_limit} onChange={(e) => edit(c.id, { admin_seat_limit: Number(e.target.value) })} /></td>
                <td>{c.active_lots}</td>
                <td>{c.open_flags > 0 ? <span className="tag" style={{ color: 'var(--warn)' }}><Icon name="flag" size={16} />{c.open_flags}</span> : '0'}</td>
                <td>{c.suspended
                  ? <span className="tag" style={{ color: 'var(--warn)' }}><Icon name="pause" size={16} />Suspended</span>
                  : <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" size={16} />Active</span>}</td>
                <td>
                  <div className="row" style={{ flexWrap: 'nowrap', gap: 8 }}>
                    <button className="btn ghost" disabled={busy} onClick={() => update(c, {})}><Icon name="check" size={16} />Save</button>
                    <button className="btn ghost" disabled={busy} onClick={() => {
                      const ask = c.suspended ? 'Restore access for this company?' : 'Suspend this company? All its users lose access.';
                      if (window.confirm(ask)) update(c, { suspended: !c.suspended });
                    }}><Icon name={c.suspended ? 'check' : 'pause'} size={16} />{c.suspended ? 'Restore' : 'Suspend'}</button>
                  </div>
                </td>
              </tr>
            ))}
            {loaded && companies.length === 0 && <tr><td colSpan={8} className="hint">No companies yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Seats count people plus open invites.</span>

      <Subscriptions companies={companies} onChange={load} />

      <h2><Icon name="mail" size={16} />Messages from the website</h2>
      <div className="tablebox">
        <table>
          <thead><tr><th>When</th><th>Type</th><th>Name</th><th>Company</th><th>Email</th><th>Message</th><th>State</th></tr></thead>
          <tbody>
            {pilots.map((x) => (
              <tr key={x.id}>
                <td>{new Date(x.created_at).toLocaleString()}</td><td>{ASK[x.kind] ?? x.kind}</td><td>{x.name}</td><td>{x.company}</td>
                <td>{x.email}</td><td style={{ whiteSpace: 'normal' }}>{x.message ?? ''}</td>
                <td>
                  <button className="btn ghost" style={{ minHeight: 36 }} disabled={busy}
                    onClick={() => run(() => db.rpc('sa_mark_request', { p_id: x.id, p_done: !x.done }))}>
                    <Icon name={x.done ? 'check' : 'clock'} size={16} />{x.done ? 'Done' : 'Open'}
                  </button>
                </td>
              </tr>
            ))}
            {loaded && pilots.length === 0 && <tr><td colSpan={7} className="hint">No messages yet.</td></tr>}
          </tbody>
        </table>
      </div>

      <h2><Icon name="flag" size={16} />Flags, newest first</h2>
      <div className="tablebox">
        <table>
          <thead><tr><th>When</th><th>Company</th><th>Type</th><th>Detail</th><th>State</th></tr></thead>
          <tbody>
            {flags.map((f) => (
              <tr key={f.id}>
                <td>{new Date(f.created_at).toLocaleString()}</td><td>{f.company}</td><td>{KIND[f.kind] ?? f.kind}</td>
                <td style={{ whiteSpace: 'normal' }}>{f.message}</td><td>{f.resolved ? 'Closed' : 'Open'}</td>
              </tr>
            ))}
            {loaded && flags.length === 0 && <tr><td colSpan={5} className="hint">No flags.</td></tr>}
          </tbody>
        </table>
      </div>
    </>
  );
}
