'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';

type Profile = { id: string; email: string; role: string; status: string; territory_id: string | null; device_id: string | null };
type Invite = { id: string; email: string; role: string; territory_id: string | null };
type Territory = { id: string; state: string; cluster: string };
type Company = { id: string; name: string; officer_seat_limit: number; admin_seat_limit: number };

const STATES = ['TN', 'MH', 'KA', 'AP', 'TS'];
const ROLE_LABEL: Record<string, string> = { owner: 'Owner', admin: 'Admin', manager: 'Manager', officer: 'Field officer' };

export default function Users() {
  const [company, setCompany] = useState<Company | null>(null);
  const [profiles, setProfiles] = useState<Profile[]>([]);
  const [invites, setInvites] = useState<Invite[]>([]);
  const [territories, setTerritories] = useState<Territory[]>([]);
  const [email, setEmail] = useState('');
  const [role, setRole] = useState('officer');
  const [territory, setTerritory] = useState('');
  const [state, setState] = useState('TN');
  const [cluster, setCluster] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [me, setMe] = useState<string | null>(null);

  const load = useCallback(async () => {
    const db = supabase();
    const { data: session } = await db.auth.getSession();
    setMe(session.session?.user.id ?? null);
    const [c, p, i, t] = await Promise.all([
      db.from('companies').select('id,name,officer_seat_limit,admin_seat_limit').maybeSingle(),
      db.from('profiles').select('id,email,role,status,territory_id,device_id').order('email'),
      db.from('invites').select('id,email,role,territory_id').is('accepted_at', null).order('email'),
      db.from('territories').select('id,state,cluster').order('state'),
    ]);
    const problem = c.error ?? p.error ?? i.error ?? t.error;
    if (problem) { setError(problem.message); return; }
    setCompany(c.data); setProfiles(p.data ?? []); setInvites(i.data ?? []); setTerritories(t.data ?? []);
  }, []);

  useEffect(() => { load(); }, [load]);

  async function run(action: () => PromiseLike<{ error: { message: string } | null }>) {
    setBusy(true); setError(null);
    const { error: problem } = await action();
    setBusy(false);
    if (problem) setError(problem.message);
    await load();
  }

  const db = supabase();
  const place = (id: string | null) => {
    const t = territories.find((x) => x.id === id);
    return t ? `${t.state} · ${t.cluster}` : 'All';
  };
  const live = profiles.filter((p) => p.status !== 'revoked');
  const officers = live.filter((p) => p.role === 'officer').length + invites.filter((i) => i.role === 'officer').length;
  const admins = live.filter((p) => ['admin', 'manager'].includes(p.role)).length + invites.filter((i) => i.role !== 'officer').length;

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
        <h1>Users</h1>
        {company && (
          <div className="row">
            <span className="tag"><Icon name="user" />Officers: {officers} of {company.officer_seat_limit}</span>
            <span className="tag"><Icon name="user" />Admins: {admins} of {company.admin_seat_limit}</span>
          </div>
        )}
      </div>

      {error && <span className="err"><Icon name="alert" />{error}</span>}

      <form className="card row" onSubmit={(e) => {
        e.preventDefault();
        run(() => db.rpc('invite_user', { p_email: email, p_role: role, p_territory: territory || null })).then(() => setEmail(''));
      }}>
        <label style={{ flex: '2 1 240px' }}>Email
          <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        </label>
        <label style={{ flex: '1 1 150px' }}>Role
          <select value={role} onChange={(e) => setRole(e.target.value)}>
            <option value="officer">Field officer</option>
            <option value="admin">Admin</option>
          </select>
        </label>
        <label style={{ flex: '1 1 180px' }}>Territory
          <select value={territory} onChange={(e) => setTerritory(e.target.value)}>
            <option value="">All</option>
            {territories.map((t) => <option key={t.id} value={t.id}>{t.state} · {t.cluster}</option>)}
          </select>
        </label>
        <button className="btn" disabled={busy}><Icon name="plus" />Invite</button>
        <span className="hint" style={{ flexBasis: '100%' }}>They sign in with this email. No password.</span>
      </form>

      <div className="tablebox">
        <table>
          <thead><tr><th>Email</th><th>Role</th><th>Territory</th><th>Phone</th><th>Status</th><th></th></tr></thead>
          <tbody>
            {profiles.map((p) => (
              <tr key={p.id}>
                <td>{p.email}{p.id === me ? ' (you)' : ''}</td>
                <td>{ROLE_LABEL[p.role] ?? p.role}</td>
                <td>{place(p.territory_id)}</td>
                <td>{p.role === 'officer' ? (p.device_id ? 'Linked' : 'Not linked') : ''}</td>
                <td>
                  {p.status === 'active' && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" size={16} />Active</span>}
                  {p.status === 'invited' && <span className="tag" style={{ color: 'var(--mut)' }}><Icon name="phone" size={16} />Needs phone</span>}
                  {p.status === 'revoked' && <span className="tag" style={{ color: 'var(--warn)' }}><Icon name="x" size={16} />Revoked</span>}
                </td>
                <td>
                  <div className="row" style={{ flexWrap: 'nowrap', gap: 8 }}>
                    {p.role === 'officer' && p.device_id && p.status !== 'revoked' && (
                      <button className="btn ghost" disabled={busy} onClick={() => {
                        if (window.confirm('Move this account to a new phone? The old phone stops working.')) run(() => db.rpc('move_device', { p_user: p.id }));
                      }}><Icon name="phone" size={16} />New phone</button>
                    )}
                    {p.status !== 'revoked' && p.role !== 'owner' && p.id !== me && (
                      <button className="btn ghost" disabled={busy} onClick={() => {
                        if (window.confirm('Revoke this user? They lose access.')) run(() => db.rpc('revoke_user', { p_user: p.id }));
                      }}><Icon name="x" size={16} />Revoke</button>
                    )}
                  </div>
                </td>
              </tr>
            ))}
            {invites.map((i) => (
              <tr key={i.id}>
                <td>{i.email}</td>
                <td>{ROLE_LABEL[i.role] ?? i.role}</td>
                <td>{place(i.territory_id)}</td>
                <td></td>
                <td><span className="tag" style={{ color: 'var(--mut)' }}><Icon name="mail" size={16} />Invited</span></td>
                <td><button className="btn ghost" disabled={busy} onClick={() => run(() => db.rpc('cancel_invite', { p_invite: i.id }))}><Icon name="x" size={16} />Cancel</button></td>
              </tr>
            ))}
            {profiles.length + invites.length === 0 && <tr><td colSpan={6} className="hint">No users yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Revoked phones lose access at next sync.</span>

      <h2><Icon name="pin" size={16} />Territories</h2>
      <form className="card row" onSubmit={(e) => {
        e.preventDefault();
        if (!company) return;
        run(() => db.from('territories').insert({ company_id: company.id, state, cluster: cluster.trim() })).then(() => setCluster(''));
      }}>
        <label style={{ flex: '1 1 120px' }}>State
          <select value={state} onChange={(e) => setState(e.target.value)}>
            {STATES.map((s) => <option key={s}>{s}</option>)}
          </select>
        </label>
        <label style={{ flex: '2 1 220px' }}>Cluster name
          <input required value={cluster} onChange={(e) => setCluster(e.target.value)} />
        </label>
        <button className="btn" disabled={busy}><Icon name="plus" />Add territory</button>
        <span className="hint" style={{ flexBasis: '100%' }}>
          {territories.length ? territories.map((t) => `${t.state} · ${t.cluster}`).join(', ') : 'None yet.'}
        </span>
      </form>
    </>
  );
}
