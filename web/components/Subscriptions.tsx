'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from './Icon';
import { supabase } from '@/lib/supabase';
import { gb, loadPlans, type Plan } from '@/lib/plan';

type Sub = { id: string; plan: string; trial_ends_on: string; paid_until: string | null; state: string; storage_bytes: number; storage_gb: number };
type Mail = { id: string; company: string; to_email: string; due_on: string; subject: string; body: string; sent_at: string | null };
const STATE: Record<string, [string, string, boolean]> = {
  active: ['Active', 'check', false], trial: ['Trial', 'clock', false], grace: ['Grace period', 'alert', true],
  trial_ended: ['Trial ended', 'lock', true], plan_ended: ['Plan ended', 'lock', true], suspended: ['Suspended', 'pause', true],
};

// Product owner only: each company's plan, trial end and paid-until date, and the reminder emails waiting to go.
// Payments are not taken here; the owner records the date a company has paid up to.
export function Subscriptions({ companies, onChange }: { companies: { id: string; name: string }[]; onChange: () => void }) {
  const [subs, setSubs] = useState<Sub[]>([]);
  const [plans, setPlans] = useState<Plan[]>([]);
  const [mail, setMail] = useState<Mail[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    const db = supabase();
    const [s, p, m] = await Promise.all([db.rpc('sa_subscriptions'), loadPlans(), db.rpc('sa_outbox')]);
    const problem = s.error?.message ?? p.error ?? m.error?.message;
    if (problem) { setError(problem); return; }
    setSubs((s.data as Sub[]) ?? []); setPlans(p.plans); setMail((m.data as Mail[]) ?? []);
  }, []);
  useEffect(() => { load(); }, [load, companies.length]);

  const edit = (id: string, change: Partial<Sub>) => setSubs((list) => list.map((s) => (s.id === id ? { ...s, ...change } : s)));
  async function run(action: () => PromiseLike<{ error: { message: string } | null }>) {
    setBusy(true); setError(null);
    const { error: e } = await action();
    setBusy(false);
    if (e) setError(e.message);
    await load(); onChange();
  }
  const waiting = mail.filter((m) => !m.sent_at);

  return (
    <>
      <h2><Icon name="cal" size={16} />Plans and payments</h2>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      <div className="tablebox">
        <table>
          <thead><tr><th>Company</th><th>Plan</th><th>Trial ends</th><th>Paid until</th><th>State</th><th>Photos</th><th></th></tr></thead>
          <tbody>
            {subs.map((s) => {
              const [label, icon, warn] = STATE[s.state] ?? [s.state, 'alert', true];
              const name = companies.find((c) => c.id === s.id)?.name ?? '';
              return (
                <tr key={s.id}>
                  <td>{name}</td>
                  <td><select aria-label={`${name} plan`} style={{ height: 40 }} value={s.plan} onChange={(e) => edit(s.id, { plan: e.target.value })}>
                    {plans.map((p) => <option key={p.key} value={p.key}>{p.label}</option>)}
                  </select></td>
                  <td><input type="date" aria-label={`${name} trial ends`} style={{ height: 40 }} value={s.trial_ends_on} onChange={(e) => edit(s.id, { trial_ends_on: e.target.value })} /></td>
                  <td><input type="date" aria-label={`${name} paid until`} style={{ height: 40 }} value={s.paid_until ?? ''} onChange={(e) => edit(s.id, { paid_until: e.target.value || null })} /></td>
                  <td><span className="tag" style={{ color: warn ? 'var(--warn)' : 'var(--grn)' }}><Icon name={icon} size={16} />{label}</span></td>
                  <td>{gb(s.storage_bytes)} of {s.storage_gb} GB</td>
                  <td><button className="btn ghost" disabled={busy || !s.trial_ends_on} onClick={() => run(() => supabase().rpc('sa_set_plan', {
                    p_company: s.id, p_plan: s.plan, p_trial_ends_on: s.trial_ends_on, p_paid_until: s.paid_until,
                  }))}><Icon name="check" size={16} />Save</button></td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <span className="hint">A new plan resets seats to that plan. After the end date, a company has 10 business days.</span>

      <h2><Icon name="mail" size={16} />Reminder emails</h2>
      <span className="hint">{waiting.length === 0 ? 'None waiting.' : `${waiting.length} waiting.`} Automatic sending is not set up yet. Send these by hand.</span>
      {mail.length > 0 && (
        <div className="tablebox">
          <table>
            <thead><tr><th>Due</th><th>Company</th><th>To</th><th>Message</th><th>State</th></tr></thead>
            <tbody>
              {mail.map((m) => (
                <tr key={m.id}>
                  <td>{m.due_on}</td><td>{m.company}</td><td>{m.to_email}</td>
                  <td style={{ whiteSpace: 'pre-line' }}><strong>{m.subject}</strong>{'\n'}{m.body}</td>
                  <td>{m.sent_at
                    ? <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" size={16} />Sent</span>
                    : <button className="btn ghost" disabled={busy} onClick={() => run(() => supabase().rpc('sa_mark_email_sent', { p_id: m.id }))}><Icon name="check" size={16} />Mark sent</button>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
