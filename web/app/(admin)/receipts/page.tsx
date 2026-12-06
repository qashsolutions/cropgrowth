'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { ReceiptDoc, type Receipt } from '@/components/ReceiptDoc';
import { supabase } from '@/lib/supabase';

type Checked = { company: string; receipt_no: string; received_on: string; seed_kg: number; moisture_pct: number; crop: string; lot_code: string };
// Set when the product domain is live. Blank means the QR holds the number and code as plain text.
const LINK = process.env.NEXT_PUBLIC_RECEIPT_LINK ?? '';

// Every seed receipt officers have issued. Open one to see what the grower was given, and print it.
export default function Receipts() {
  const [list, setList] = useState<Receipt[]>([]);
  const [q, setQ] = useState('');
  const [open, setOpen] = useState<Receipt | null>(null);
  const [qr, setQr] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [check, setCheck] = useState({ no: '', code: '' });
  const [found, setFound] = useState<Checked | 'none' | null>(null);

  const load = useCallback(async () => {
    const { data, error: e } = await supabase().rpc('receipt_list').order('received_on', { ascending: false }).limit(500);
    if (e) setError(e.message); else setList((data as Receipt[]) ?? []);
  }, []);
  useEffect(() => { load(); }, [load]);

  async function show(r: Receipt) {
    setOpen(r); setQr(null);
    // The QR text is rule R19. The server works it out; this page only draws it.
    const { data, error: e } = await supabase().rpc('receipt_qr', { p_no: r.receipt_no, p_code: r.check_code, p_link: LINK });
    if (e) setError(e.message); else setQr(data as string);
  }
  async function runCheck(e: React.FormEvent) {
    e.preventDefault(); setFound(null);
    const { data, error: err } = await supabase().rpc('receipt_check', { p_no: check.no, p_code: check.code });
    if (err) { setError(err.message); return; }
    setFound((data as Checked[])?.[0] ?? 'none');
  }

  const words = q.trim().toLowerCase();
  const rows = list.filter((r) => !words || [r.receipt_no, r.lot_code, r.grower, r.village, r.organiser, r.officer, r.handed_name ?? '', r.crop].join(' ').toLowerCase().includes(words));

  if (open) return (
    <>
      <h1 className="noprint">Seed receipt</h1>
      <div className="row noprint">
        <button className="btn ghost" onClick={() => setOpen(null)}><Icon name="x" />Back to receipts</button>
        <button className="btn" onClick={() => window.print()}><Icon name="down" />Print or save as PDF</button>
      </div>
      {error && <span className="err noprint"><Icon name="alert" />{error}</span>}
      <ReceiptDoc r={open} qr={qr} />
    </>
  );

  return (
    <>
      <h1>Receipts</h1>
      <span className="hint">Seed your officers received, with proof.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}

      <h2><Icon name="search" size={16} />Find a receipt</h2>
      <label>Number, lot, grower or officer
        <input value={q} onChange={(e) => setQ(e.target.value)} />
      </label>
      <div className="tablebox">
        <table>
          <thead><tr><th>Number</th><th>Date</th><th>Lot</th><th>Grower</th><th>Seed kg</th><th>Handed over by</th><th>Officer</th><th>Open</th></tr></thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.id}>
                <td><strong>{r.receipt_no}</strong></td><td>{r.received_on}</td><td>{r.lot_code}</td><td>{r.grower}, {r.village}</td><td>{Number(r.seed_kg)}</td>
                <td>{r.handed_name ? <span className="tag"><Icon name={r.signature ? 'check' : 'alert'} size={16} />{r.handed_name}{r.signature ? ', signed' : ', not signed'}</span> : <span className="hint">Not recorded</span>}</td>
                <td>{r.officer}</td>
                <td><button className="btn ghost" style={{ minHeight: 40 }} onClick={() => show(r)}><Icon name="right" size={16} />Open</button></td>
              </tr>
            ))}
            {rows.length === 0 && <tr><td colSpan={8} className="hint">No receipts found.</td></tr>}
          </tbody>
        </table>
      </div>

      <h2><Icon name="check" size={16} />Check a receipt</h2>
      <span className="hint">Type the number and check code printed on it.</span>
      <form className="card row" onSubmit={runCheck}>
        <label style={{ flex: '1 1 200px' }}>Receipt number
          <input required placeholder="R-3F2A9-1BC4D" value={check.no} onChange={(e) => setCheck({ ...check, no: e.target.value })} />
        </label>
        <label style={{ flex: '1 1 160px' }}>Check code
          <input required minLength={8} maxLength={8} value={check.code} onChange={(e) => setCheck({ ...check, code: e.target.value })} />
        </label>
        <button className="btn"><Icon name="check" />Check</button>
      </form>
      {found === 'none' && <span className="err"><Icon name="alert" />No receipt matches. Do not trust it.</span>}
      {found && found !== 'none' && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />Real receipt. {found.company}: {Number(found.seed_kg)} kg, lot {found.lot_code}, {found.received_on}.</span>}
    </>
  );
}
