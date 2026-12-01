'use client';
import { useState } from 'react';
import { Icon } from './Icon';
import { supabase } from '@/lib/supabase';

export function PilotForm() {
  const [f, setF] = useState({ name: '', company: '', email: '', officers: '', message: '' });
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const set = (k: keyof typeof f) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setF({ ...f, [k]: e.target.value });

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true); setError(null);
    const { error: problem } = await supabase().from('pilot_requests').insert({
      name: f.name.trim(), company: f.company.trim(), email: f.email.trim().toLowerCase(),
      officers: f.officers ? Number(f.officers) : null, message: f.message.trim() || null,
    });
    setBusy(false);
    if (problem) setError('That did not send. Check the details and try again.'); else setSent(true);
  }

  if (sent) return <div className="mk-card"><span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />Thanks. We will write to you soon.</span></div>;

  return (
    <form className="mk-card mk-form" onSubmit={submit}>
      <label>Your name<input required maxLength={80} value={f.name} onChange={set('name')} autoComplete="name" /></label>
      <label>Company<input required maxLength={120} value={f.company} onChange={set('company')} autoComplete="organization" /></label>
      <label>Work email<input type="email" required maxLength={160} value={f.email} onChange={set('email')} autoComplete="email" /></label>
      <label>Field officers<input type="number" min={1} value={f.officers} onChange={set('officers')} /></label>
      <label className="full">What do you grow?<textarea maxLength={1000} value={f.message} onChange={set('message')} /></label>
      <div className="full" style={{ display: 'flex', flexWrap: 'wrap', gap: 12, alignItems: 'center' }}>
        <button className="btn" disabled={busy}><Icon name="mail" />{busy ? 'Sending' : 'Request a pilot'}</button>
        {error && <span className="err"><Icon name="alert" />{error}</span>}
      </div>
    </form>
  );
}
