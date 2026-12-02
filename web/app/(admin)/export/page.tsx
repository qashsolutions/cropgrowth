'use client';
import { useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { fetchAll } from '@/lib/fetchAll';
import { toCsv } from '@/lib/csv';

const SETS: Record<string, { label: string; table: string; order: string }> = {
  visits: { label: 'Visits', table: 'visits', order: 'visited_at' },
  lots: { label: 'Lots', table: 'lots', order: 'created_at' },
  growers: { label: 'Growers', table: 'growers', order: 'created_at' },
  organisers: { label: 'Organisers', table: 'organisers', order: 'code' },
  plots: { label: 'Plots', table: 'plots', order: 'created_at' },
  pickings: { label: 'Pickings', table: 'pickings', order: 'picked_on' },
  receipts: { label: 'Seed receipts', table: 'seed_receipts', order: 'received_on' },
  lab: { label: 'Lab results', table: 'lab_results', order: 'tested_on' },
};
const HIDDEN = ['selfie_path', 'boundary'];

export default function Export() {
  const [set, setSet] = useState('visits');
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function download() {
    setBusy(true); setError(null); setNote(null);
    const s = SETS[set];
    const { data, error: e } = await fetchAll<Record<string, unknown>>((from, to) => supabase().from(s.table).select('*').order(s.order, { ascending: false }).order('id').range(from, to));
    setBusy(false);
    if (e) { setError(e.message); return; }
    if (!data || data.length === 0) { setNote('Nothing to export yet.'); return; }
    const rows = data.map((r: Record<string, unknown>) => Object.fromEntries(Object.entries(r).filter(([k]) => !HIDDEN.includes(k))));
    const url = URL.createObjectURL(new Blob([toCsv(rows)], { type: 'text/csv' }));
    const a = document.createElement('a');
    a.href = url; a.download = `${set}-${new Date().toISOString().slice(0, 10)}.csv`; a.click();
    URL.revokeObjectURL(url);
    setNote(`${data.length} rows saved.${data.length === 5000 ? ' Only the newest 5000 are included.' : ''}`);
  }

  return (
    <>
      <h1>Export</h1>
      <span className="hint">Pick a data set. Save it as a CSV file.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      <div className="card row" style={{ maxWidth: 560 }}>
        <label style={{ flex: '1 1 220px' }}>Data
          <select value={set} onChange={(e) => setSet(e.target.value)}>
            {Object.entries(SETS).map(([k, v]) => <option key={k} value={k}>{v.label}</option>)}
          </select>
        </label>
        <button className="btn" disabled={busy} onClick={download}><Icon name="down" />Download CSV</button>
        {note && <span className="hint" style={{ flexBasis: '100%' }}>{note}</span>}
      </div>
      <span className="hint">You only get your own company&apos;s records.</span>
    </>
  );
}
