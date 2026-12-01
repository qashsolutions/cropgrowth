'use client';
import { useState } from 'react';
import { Icon } from '@/components/Icon';
import { sendSignInLink } from '@/lib/auth';

export default function Login() {
  const [email, setEmail] = useState('');
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true); setError(null);
    const problem = await sendSignInLink(email);
    setBusy(false);
    if (!problem) setSent(true);
    else if (/rate limit/i.test(problem)) setError('Too many emails sent. Try again in an hour.');
    else setError(problem);
  }

  return (
    <div className="center">
      <form onSubmit={submit} className="card" style={{ width: '100%', maxWidth: 420, display: 'flex', flexDirection: 'column', gap: 16, padding: 28 }}>
        <h1>Sign in</h1>
        {sent ? (
          <>
            <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="mail" />Check your email.</span>
            <span className="hint">Open the link on this computer.</span>
          </>
        ) : (
          <>
            <label>Email
              <input type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
            </label>
            <button className="btn" disabled={busy}><Icon name="mail" />{busy ? 'Sending' : 'Email me a link'}</button>
            <span className="hint">Officers: record visits in the phone app.</span>
          </>
        )}
        {error && <span className="err"><Icon name="alert" />{error}</span>}
      </form>
    </div>
  );
}
