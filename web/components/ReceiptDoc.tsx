import qrcode from 'qrcode-generator';

export type Receipt = {
  id: string; receipt_no: string; check_code: string; received_on: string; received_at: string; seed_kg: number; moisture_pct: number; method: string | null;
  handed_by: string | null; handed_name: string | null; signature: string | null; lot_code: string; crop: string; hybrid: string; grower: string; village: string;
  state: string; organiser: string; officer: string; company: string;
};

// A QR code as plain squares. The text inside it comes from the server (rule R19); this only draws it.
export function QrCode({ text, size = 150 }: { text: string; size?: number }) {
  const q = qrcode(0, 'M'); q.addData(text); q.make();
  const n = q.getModuleCount();
  const cells: string[] = [];
  for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) if (q.isDark(r, c)) cells.push(`M${c} ${r}h1v1h-1z`);
  return <svg role="img" aria-label="QR code" width={size} height={size} viewBox={`0 0 ${n} ${n}`} shapeRendering="crispEdges" style={{ background: '#fff' }}><path d={cells.join('')} fill="#000" /></svg>;
}

const place = (v: string) => (v === 'farm' ? 'Farm' : 'Company point');
const cap = (v: string) => v.replace(/_/g, ' ').replace(/^./, (m) => m.toUpperCase());

// The same receipt the officer shares from the phone, drawn from the synced record.
export function ReceiptDoc({ r, qr }: { r: Receipt; qr: string | null }) {
  const rows: [string, string][] = [
    ['Date', r.received_on], ['Lot', r.lot_code], ['Crop', `${cap(r.crop)} · ${r.hybrid}`], ['Grower', `${r.grower}, ${r.village}`],
    ['Seed weight', `${Number(r.seed_kg)} kg`], ['Moisture', `${Number(r.moisture_pct)}%`], ['Received at', place(r.received_at)],
    ['Extraction', r.method ?? ''], ['Handed over by', [r.handed_by, r.handed_name].filter(Boolean).join(' · ')], ['Received by', r.officer],
  ];
  return (
    <div className="card receipt-doc" style={{ maxWidth: 560, display: 'grid', gap: 12 }}>
      <span className="hint">{r.company}</span>
      <strong style={{ fontSize: 22 }}>Seed receipt</strong>
      <strong>{r.receipt_no}</strong>
      <table><tbody>{rows.filter(([, v]) => v).map(([k, v]) => <tr key={k}><td className="hint" style={{ width: 150 }}>{k}</td><td>{v}</td></tr>)}</tbody></table>
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 24, alignItems: 'flex-end', justifyContent: 'space-between' }}>
        <div>
          <span className="hint">Signature of {r.handed_name || 'the person handing over'}</span>
          <svg role="img" aria-label="Signature" viewBox="0 0 600 200" width={240} height={80} style={{ display: 'block', border: '1px solid var(--line)', borderRadius: 8, background: '#fff' }}>
            {r.signature && <path d={r.signature} fill="none" stroke="#000" strokeWidth={3} strokeLinecap="round" strokeLinejoin="round" />}
          </svg>
          {!r.signature && <span className="hint">No signature on this receipt.</span>}
        </div>
        <div>
          {qr && <QrCode text={qr} />}
          <span className="hint" style={{ display: 'block' }}>Check code {r.check_code}</span>
        </div>
      </div>
    </div>
  );
}
