'use client';
import { Suspense, useEffect, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';

type Checked = { company: string; receipt_no: string; received_on: string; seed_kg: number; moisture_pct: number; crop: string; lot_code: string; received_at: string };

// The page a receipt's QR code opens. No sign-in. It shows the few facts printed on the receipt, and no names.
function Check() {
  const params = useSearchParams();
  const [form, setForm] = useState({ no: params.get('r') ?? '', code: params.get('c') ?? '' });
  const [found, setFound] = useState<Checked | 'none' | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function run(no: string, code: string) {
    setBusy(true); setError(null); setFound(null);
    const { data, error: e } = await supabase().rpc('receipt_check', { p_no: no, p_code: code });
    setBusy(false);
    if (e) setError('Could not check now. Try again.'); else setFound((data as Checked[])?.[0] ?? 'none');
  }
  // A scanned QR code carries both values, so the answer shows straight away.
  useEffect(() => { const no = params.get('r'), code = params.get('c'); if (no && code) run(no, code); }, [params]);

  return (
    <main className="mk-wrap" style={{ maxWidth: 560, padding: '48px 20px', display: 'grid', gap: 16 }}>
      <Link href="/" className="mk-brand">Cropgrowth</Link>
      <h1>Check a seed receipt</h1>
      <span className="hint">Type the number and check code printed on it.</span>
      <form className="card" style={{ display: 'grid', gap: 12 }} onSubmit={(e) => { e.preventDefault(); run(form.no, form.code); }}>
        <label>Receipt number
          <input required placeholder="R-3F2A9-1BC4D" value={form.no} onChange={(e) => setForm({ ...form, no: e.target.value })} />
        </label>
        <label>Check code
          <input required minLength={8} maxLength={8} value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} />
        </label>
        <button className="btn" disabled={busy}><Icon name="check" />Check receipt</button>
      </form>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {found === 'none' && <span className="err"><Icon name="alert" />No receipt matches. Do not trust it.</span>}
      {found && found !== 'none' && (
        <div className="card" style={{ display: 'grid', gap: 8 }}>
          <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />This receipt is real.</span>
          <table><tbody>
            <tr><td className="hint">Company</td><td>{found.company}</td></tr>
            <tr><td className="hint">Number</td><td>{found.receipt_no}</td></tr>
            <tr><td className="hint">Date</td><td>{found.received_on}</td></tr>
            <tr><td className="hint">Seed weight</td><td>{Number(found.seed_kg)} kg</td></tr>
            <tr><td className="hint">Moisture</td><td>{Number(found.moisture_pct)}%</td></tr>
            <tr><td className="hint">Crop</td><td>{found.crop.replace(/_/g, ' ')}</td></tr>
            <tr><td className="hint">Lot</td><td>{found.lot_code}</td></tr>
          </tbody></table>
          <span className="hint">If the paper says something else, tell the company.</span>
        </div>
      )}
    </main>
  );
}

export default function CheckPage() { return <Suspense><Check /></Suspense>; }
