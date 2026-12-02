'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { PlanCard } from '@/components/PlanCard';
import { supabase } from '@/lib/supabase';

type Company = { id: string; name: string; plan: string; officer_seat_limit: number; admin_seat_limit: number; area_unit: string; settings: { selfie_mode?: string } };
type SignIn = { id: number; user_id: string; at: string; ip: string | null; user_agent: string | null; device_id: string | null };

const SELFIE: Record<string, string> = { every_visit: 'Every visit', first_of_day: 'First visit of the day', off: 'Off' };
const browser = (ua: string | null) => {
  if (!ua) return '';
  if (/Edg\//.test(ua)) return 'Edge';
  if (/Chrome\//.test(ua)) return 'Chrome';
  if (/Firefox\//.test(ua)) return 'Firefox';
  if (/Safari\//.test(ua)) return 'Safari';
  return 'Other';
};

export default function Settings() {
  const [company, setCompany] = useState<Company | null>(null);
  const [name, setName] = useState('');
  const [unit, setUnit] = useState('acre');
  const [selfie, setSelfie] = useState('every_visit');
  const [signIns, setSignIns] = useState<SignIn[]>([]);
  const [emails, setEmails] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    const db = supabase();
    const [c, s, p] = await Promise.all([
      db.from('companies').select('id,name,plan,officer_seat_limit,admin_seat_limit,area_unit,settings').maybeSingle(),
      db.from('sign_ins').select('id,user_id,at,ip,user_agent,device_id').order('at', { ascending: false }).limit(25),
      db.from('profiles').select('id,email'),
    ]);
    const problem = c.error ?? s.error ?? p.error;
    if (problem) { setError(problem.message); return; }
    if (c.data) {
      setCompany(c.data as Company); setName(c.data.name); setUnit(c.data.area_unit);
      setSelfie(c.data.settings?.selfie_mode ?? 'every_visit');
    }
    setSignIns((s.data as SignIn[]) ?? []);
    setEmails(Object.fromEntries((p.data ?? []).map((x: { id: string; email: string }) => [x.id, x.email])));
  }, []);

  useEffect(() => { load(); }, [load]);

  async function save(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true); setError(null); setSaved(false);
    const { error: problem } = await supabase().rpc('update_company_settings', { p_name: name, p_area_unit: unit, p_selfie_mode: selfie });
    setBusy(false);
    if (problem) setError(problem.message); else setSaved(true);
    await load();
  }

  return (
    <>
      <h1>Settings</h1>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {saved && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />Saved.</span>}

      <PlanCard />
      <h2><Icon name="building" size={16} />Company</h2>
      <form className="card row" onSubmit={save}>
        <label style={{ flex: '2 1 260px' }}>Company name
          <input required maxLength={80} value={name} onChange={(e) => setName(e.target.value)} />
        </label>
        <label style={{ flex: '1 1 160px' }}>Area unit
          <select value={unit} onChange={(e) => setUnit(e.target.value)}>
            <option value="acre">Acres</option><option value="gunta">Guntas</option><option value="cent">Cents</option><option value="hectare">Hectares</option>
          </select>
        </label>
        <label style={{ flex: '1 1 220px' }}>Officer selfie
          <select value={selfie} onChange={(e) => setSelfie(e.target.value)}>
            {Object.entries(SELFIE).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
        <button className="btn" disabled={busy}><Icon name="check" />Save</button>
        <span className="hint" style={{ flexBasis: '100%' }}>The area unit locks once a plot exists.</span>
      </form>

      <h2><Icon name="list" size={16} />Your plan</h2>
      <div className="card row" style={{ gap: 32 }}>
        <div><div className="hint">Plan</div><strong style={{ textTransform: 'capitalize' }}>{company?.plan ?? ''}</strong></div>
        <div><div className="hint">Officer seats</div><strong>{company?.officer_seat_limit ?? ''}</strong></div>
        <div><div className="hint">Admin seats</div><strong>{company?.admin_seat_limit ?? ''}</strong></div>
        <span className="hint" style={{ flexBasis: '100%' }}>Need more seats? Ask us and we will add them.</span>
      </div>

      <h2><Icon name="clock" size={16} />Recent sign-ins</h2>
      <div className="tablebox">
        <table>
          <thead><tr><th>When</th><th>Who</th><th>From</th><th>Using</th><th>Address</th></tr></thead>
          <tbody>
            {signIns.map((s) => (
              <tr key={s.id}>
                <td>{new Date(s.at).toLocaleString()}</td>
                <td>{emails[s.user_id] ?? 'Unknown'}</td>
                <td>{s.device_id === 'web' ? 'Website' : 'Phone'}</td>
                <td>{browser(s.user_agent)}</td>
                <td>{s.ip ?? 'Not recorded'}</td>
              </tr>
            ))}
            {signIns.length === 0 && <tr><td colSpan={5} className="hint">No sign-ins recorded yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Manage people on the Users page.</span>
    </>
  );
}
