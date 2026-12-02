'use client';
import { useState } from 'react';
import { Icon } from './Icon';
import { supabase } from '@/lib/supabase';

const KINDS = [
  ['question', 'Ask a question', 'Your question'],
  ['feature', 'Request a feature', 'What should it do?'],
  ['trial', 'Start a free month', 'What do you grow? How many officers?'],
] as const;

export function AskForm() {
  const [f, setF] = useState({ kind: 'question', name: '', company: '', email: '', message: '', website: '' });
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const set = (k: keyof typeof f) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => setF({ ...f, [k]: e.target.value });
  const prompt = KINDS.find(([k]) => k === f.kind)![2];

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (f.website) { setSent(true); return; } // Hidden field. Only a bot fills it.
    setBusy(true); setError(null);
    const { error: problem } = await supabase().from('pilot_requests').insert({
      kind: f.kind, name: f.name.trim(), company: f.company.trim(), email: f.email.trim().toLowerCase(), message: f.message.trim(),
    });
    setBusy(false);
    if (!problem) { setSent(true); return; }
    setError(problem.message.includes('Too many') ? 'We are busy right now. Try again in an hour.' : 'That did not send. Check the details and try again.');
  }

  if (sent) return <div className="mk-card"><span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />Thanks. We will write to you soon.</span></div>;

  return (
    <form className="mk-card mk-form" onSubmit={submit}>
      <label className="full">I want to
        <select value={f.kind} onChange={set('kind')}>{KINDS.map(([k, label]) => <option key={k} value={k}>{label}</option>)}</select>
      </label>
      <label>Your name<input required maxLength={80} value={f.name} onChange={set('name')} autoComplete="name" /></label>
      <label>Company<input required maxLength={120} value={f.company} onChange={set('company')} autoComplete="organization" /></label>
      <label className="full">Work email<input type="email" required maxLength={160} value={f.email} onChange={set('email')} autoComplete="email" /></label>
      <label className="full">{prompt}<textarea required maxLength={1000} value={f.message} onChange={set('message')} /></label>
      <label className="mk-trap" aria-hidden="true">Website<input tabIndex={-1} autoComplete="off" value={f.website} onChange={set('website')} /></label>
      <div className="full" style={{ display: 'flex', flexWrap: 'wrap', gap: 12, alignItems: 'center' }}>
        <button className="btn" disabled={busy}><Icon name="mail" />{busy ? 'Sending' : 'Send'}</button>
        {error && <span className="err"><Icon name="alert" />{error}</span>}
      </div>
    </form>
  );
}
