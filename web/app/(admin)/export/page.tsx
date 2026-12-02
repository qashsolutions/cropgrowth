'use client';
import { useState } from 'react';
import { zipSync } from 'fflate';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { fetchAll } from '@/lib/fetchAll';
import { flatten, toCsv } from '@/lib/csv';
import { toXlsx } from '@/lib/xlsx';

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
const MAX_PHOTOS = 200;                 // one zip is built in the browser's memory, so it is kept modest
const today = () => new Date().toISOString().slice(0, 10);

function save(bytes: BlobPart, type: string, name: string) {
  const url = URL.createObjectURL(new Blob([bytes], { type }));
  const a = document.createElement('a');
  a.href = url; a.download = name; a.click();
  URL.revokeObjectURL(url);
}

export default function Export() {
  const [set, setSet] = useState('visits');
  const [format, setFormat] = useState<'xlsx' | 'csv'>('xlsx');
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [from, setFrom] = useState(() => new Date(Date.now() - 7 * 86400000).toISOString().slice(0, 10));
  const [to, setTo] = useState(today);
  const [photoNote, setPhotoNote] = useState<string | null>(null);

  async function download() {
    setBusy(true); setError(null); setNote(null);
    const s = SETS[set];
    const { data, error: e } = await fetchAll<Record<string, unknown>>((a, b) => supabase().from(s.table).select('*').order(s.order, { ascending: false }).order('id').range(a, b));
    setBusy(false);
    if (e) { setError(e.message); return; }
    if (data.length === 0) { setNote('Nothing to export yet.'); return; }
    const rows = data.map((r) => Object.fromEntries(Object.entries(r).filter(([k]) => !HIDDEN.includes(k))));
    const name = `${set}-${today()}`;
    if (format === 'csv') save(toCsv(rows), 'text/csv', `${name}.csv`);
    else save(toXlsx(flatten(rows), s.label) as BlobPart, 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', `${name}.xlsx`);
    setNote(`${data.length} rows saved.`);
  }

  // Field photos for a date range, as one zip, so the company can keep its own copy.
  async function photos() {
    setBusy(true); setError(null); setPhotoNote(null);
    const db = supabase();
    const { data, error: e } = await db.from('visit_photos').select('path,taken_at:created_at').gte('created_at', `${from}T00:00:00+05:30`).lte('created_at', `${to}T23:59:59+05:30`).order('created_at').limit(MAX_PHOTOS + 1);
    if (e) { setBusy(false); setError(e.message); return; }
    const list = (data as { path: string }[]) ?? [];
    if (list.length === 0) { setBusy(false); setPhotoNote('No photos in those dates.'); return; }
    const files: Record<string, Uint8Array> = {};
    let failed = 0;
    for (const p of list.slice(0, MAX_PHOTOS)) {
      const { data: blob, error: problem } = await db.storage.from('visit-photos').download(p.path);
      if (problem || !blob) { failed++; continue; }
      files[p.path.split('/').slice(1).join('_')] = new Uint8Array(await blob.arrayBuffer());   // visitId_photo-1.jpg
      setPhotoNote(`${Object.keys(files).length} of ${Math.min(list.length, MAX_PHOTOS)} fetched`);
    }
    setBusy(false);
    if (Object.keys(files).length === 0) { setError('The photos could not be fetched.'); return; }
    save(zipSync(files, { level: 0 }) as BlobPart, 'application/zip', `photos-${from}-to-${to}.zip`);
    setPhotoNote(`${Object.keys(files).length} photos saved.${list.length > MAX_PHOTOS ? ` Only the first ${MAX_PHOTOS}. Pick fewer days for the rest.` : ''}${failed ? ` ${failed} could not be fetched.` : ''}`);
  }

  return (
    <>
      <h1>Export</h1>
      <span className="hint">Take your data out. It is yours.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}

      <h2><Icon name="list" size={16} />Records</h2>
      <div className="card row" style={{ maxWidth: 720 }}>
        <label style={{ flex: '1 1 200px' }}>Data
          <select value={set} onChange={(e) => setSet(e.target.value)}>
            {Object.entries(SETS).map(([k, v]) => <option key={k} value={k}>{v.label}</option>)}
          </select>
        </label>
        <label style={{ flex: '1 1 160px' }}>File type
          <select value={format} onChange={(e) => setFormat(e.target.value as 'xlsx' | 'csv')}>
            <option value="xlsx">Excel (.xlsx)</option><option value="csv">CSV</option>
          </select>
        </label>
        <button className="btn" disabled={busy} onClick={download}><Icon name="down" />Download</button>
        {note && <span className="hint" style={{ flexBasis: '100%' }}>{note}</span>}
      </div>

      <h2><Icon name="cam" size={16} />Field photos</h2>
      <div className="card row" style={{ maxWidth: 720 }}>
        <label style={{ flex: '1 1 160px' }}>From<input type="date" value={from} max={to} onChange={(e) => setFrom(e.target.value)} /></label>
        <label style={{ flex: '1 1 160px' }}>To<input type="date" value={to} min={from} max={today()} onChange={(e) => setTo(e.target.value)} /></label>
        <button className="btn" disabled={busy} onClick={photos}><Icon name="down" />Download photos</button>
        {photoNote && <span className="hint" style={{ flexBasis: '100%' }}>{photoNote}</span>}
      </div>
      <span className="hint">Up to {MAX_PHOTOS} photos in one zip file. Selfies are not included.</span>

      <h2><Icon name="chart" size={16} />Reports as PDF</h2>
      <span className="hint">Open Team and lots. Press Print or save PDF.</span>
      <span className="hint">You only get your own company&apos;s records.</span>
    </>
  );
}
