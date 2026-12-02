'use client';
import { useEffect, useMemo, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { fetchAll } from '@/lib/fetchAll';
import { toXlsx } from '@/lib/xlsx';
import { readSheet, key, type SheetRow } from '@/lib/readSheet';
import { useAccess } from '@/lib/access-context';
import { CROPS, CROP_LABEL } from '@/lib/defaults';

// Bulk upload from the company's own spreadsheets. The file is read in the browser, every row is checked,
// and nothing is saved until the admin presses Import. Fixed checks only; no AI.
type Col = { name: string; required: boolean; hint: string; example: string };
type Checked = { line: number; values: Record<string, unknown> | null; problem: string | null; text: string };
type Kind = { label: string; table: string; cols: Col[]; check: (r: SheetRow) => Record<string, unknown> | string; same: (r: Record<string, unknown>) => string; existing: string };

const STATES: Record<string, string> = { tn: 'TN', 'tamil nadu': 'TN', mh: 'MH', maharashtra: 'MH', ka: 'KA', karnataka: 'KA', ap: 'AP', 'andhra pradesh': 'AP', ts: 'TS', telangana: 'TS' };
const METHODS: Record<string, string> = { '': 'hand', hand: 'hand', 'hand crossing': 'hand', 'male sterile genetic': 'male_sterile_genetic', gms: 'male_sterile_genetic', 'male sterile cytoplasmic': 'male_sterile_cytoplasmic', cms: 'male_sterile_cytoplasmic' };
const cropOf = (v: string) => CROPS.find((c) => c === key(v) || key(CROP_LABEL[c]) === key(v) || (key(v) === 'chili' && c === 'chilli')) ?? null;
const number = (v: string) => (v === '' ? null : /^-?[\d,]*\.?\d+$/.test(v) ? Number(v.replace(/,/g, '')) : NaN);
const long = (label: string, v: string, max: number) => (v.length > max ? `${label} is over ${max} letters.` : null);

const KINDS: Record<string, Kind> = {
  past_results: {
    label: 'Past season results', table: 'past_results', existing: 'season,year,crop,hybrid,grower,village,received_kg',
    cols: [
      { name: 'Season', required: true, hint: 'Kharif or Rabi', example: 'Rabi' }, { name: 'Year', required: true, hint: '2000 to 2100', example: '2025' },
      { name: 'Crop', required: true, hint: 'One of our 11 crops', example: 'Tomato' }, { name: 'Hybrid', required: true, hint: 'Your hybrid name', example: 'TH-101' },
      { name: 'Grower', required: false, hint: 'Name', example: 'R. Kumar' }, { name: 'Village', required: false, hint: 'Name', example: 'Hosur' },
      { name: 'Area', required: false, hint: 'A number above zero', example: '0.5' }, { name: 'Expected kg', required: false, hint: 'Needed for the past ratio', example: '24' },
      { name: 'Received kg', required: true, hint: 'Clean seed weight', example: '19.5' },
    ],
    check: (r) => {
      const season = r.season ?? '', year = Number(r.year), crop = cropOf(r.crop ?? ''), hybrid = r.hybrid ?? '';
      const area = number(r.area ?? ''), expected = number(r.expected_kg ?? ''), received = number(r.received_kg ?? '');
      if (!/^[A-Za-z ]{2,20}$/.test(season)) return 'Season must be letters, like Kharif.';
      if (!Number.isInteger(year) || year < 2000 || year > 2100) return 'Year must be 2000 to 2100.';
      if (!crop) return `Crop "${(r.crop ?? '').slice(0, 20)}" is not on our list.`;
      if (hybrid.length < 1 || hybrid.length > 80) return 'Hybrid is missing or too long.';
      if (received === null) return 'Received kg is missing.';
      if (Number.isNaN(received) || received < 0 || received >= 10000000) return 'Received kg is not a valid number.';
      if (expected !== null && (Number.isNaN(expected) || expected < 0 || expected >= 10000000)) return 'Expected kg is not a valid number.';
      if (area !== null && (Number.isNaN(area) || area <= 0 || area >= 100000)) return 'Area is not a valid number.';
      return long('Grower', r.grower ?? '', 120) ?? long('Village', r.village ?? '', 80)
        ?? { season: season[0].toUpperCase() + season.slice(1).toLowerCase(), year, crop, hybrid, grower: r.grower || null, village: r.village || null, area, expected_kg: expected, received_kg: received };
    },
    same: (r) => [r.season, r.year, r.crop, r.hybrid, r.grower ?? '', r.village ?? '', Number(r.received_kg)].join('|').toLowerCase(),
  },
  hybrids: {
    label: 'Hybrids', table: 'hybrids', existing: 'name',
    cols: [
      { name: 'Name', required: true, hint: 'Each name once', example: 'TH-101' }, { name: 'Crop', required: true, hint: 'One of our 11 crops', example: 'Tomato' },
      { name: 'Method', required: false, hint: 'Hand, GMS or CMS', example: 'Hand' }, { name: 'Code', required: false, hint: '4 digits', example: '1234' },
      { name: 'Female code', required: false, hint: '4 letters or digits', example: 'F12A' }, { name: 'Male code', required: false, hint: '4 letters or digits', example: 'M34B' },
    ],
    check: (r) => {
      const name = r.name ?? '', crop = cropOf(r.crop ?? ''), method = METHODS[(r.method ?? '').toLowerCase().replace(/[^a-z ]/g, ' ').replace(/\s+/g, ' ').trim()];
      const code = r.code ?? '', f = (r.female_code ?? '').toUpperCase(), m = (r.male_code ?? '').toUpperCase();
      if (name.length < 1 || name.length > 80) return 'Name is missing or too long.';
      if (!crop) return `Crop "${(r.crop ?? '').slice(0, 20)}" is not on our list.`;
      if (!method) return 'Method must be Hand, GMS or CMS.';
      if (code && !/^[0-9]{4}$/.test(code)) return 'Code must be 4 digits.';
      if ((f && !/^[A-Z0-9]{4}$/.test(f)) || (m && !/^[A-Z0-9]{4}$/.test(m))) return 'Parent codes need 4 letters or digits.';
      return { name, crop, method, code: code || null, female_code: f || null, male_code: m || null };
    },
    same: (r) => String(r.name).toLowerCase(),
  },
  organisers: {
    label: 'Organisers', table: 'organisers', existing: 'code',
    cols: [
      { name: 'Code', required: true, hint: '3 digits, each once', example: '001' }, { name: 'Name', required: true, hint: 'Full name', example: 'S. Murugan' },
      { name: 'Village', required: true, hint: 'Name', example: 'Hosur' }, { name: 'Taluk', required: false, hint: 'Name', example: 'Hosur' },
      { name: 'District', required: true, hint: 'Name', example: 'Krishnagiri' }, { name: 'State', required: true, hint: 'TN, MH, KA, AP or TS', example: 'TN' },
      { name: 'Pincode', required: false, hint: '6 digits', example: '635109' }, { name: 'Mobile', required: false, hint: '10 digits', example: '9876543210' },
    ],
    check: (r) => {
      const code = (r.code ?? '').padStart(3, '0'), state = STATES[(r.state ?? '').toLowerCase()];
      if (!/^[0-9]{3}$/.test(code)) return 'Code must be 3 digits.';
      if (!(r.name ?? '').trim() || (r.name ?? '').length > 120) return 'Name is missing or too long.';
      if (!r.village || !r.district) return 'Village and district are needed.';
      if (!state) return 'State must be TN, MH, KA, AP or TS.';
      if (r.pincode && !/^[0-9]{6}$/.test(r.pincode)) return 'Pincode must be 6 digits.';
      if (r.mobile && !/^[0-9]{10}$/.test(r.mobile)) return 'Mobile must be 10 digits.';
      return long('Village', r.village, 80) ?? long('District', r.district, 80) ?? long('Taluk', r.taluk ?? '', 80)
        ?? { code, name: r.name.trim(), village: r.village, taluk: r.taluk || null, district: r.district, state, pincode: r.pincode || null, mobile: r.mobile || null };
    },
    same: (r) => String(r.code),
  },
};

export default function Import() {
  const access = useAccess();
  const canEdit = ['owner', 'admin'].includes(access?.role ?? '');
  const [kind, setKind] = useState('past_results');
  const [ids, setIds] = useState<{ company: string; user: string } | null>(null);
  const [fileName, setFileName] = useState('');
  const [rows, setRows] = useState<Checked[]>([]);
  const [missing, setMissing] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [note, setNote] = useState<string | null>(null);
  const k = KINDS[kind];

  useEffect(() => {
    const db = supabase();
    Promise.all([db.from('companies').select('id').maybeSingle(), db.auth.getUser()]).then(([c, u]) => {
      if (c.data?.id && u.data.user) setIds({ company: c.data.id, user: u.data.user.id });
    });
  }, []);

  const reset = () => { setRows([]); setMissing([]); setFileName(''); setError(null); };
  const good = useMemo(() => rows.filter((r) => r.values), [rows]);
  const bad = useMemo(() => rows.filter((r) => !r.values), [rows]);

  async function pick(file: File | undefined) {
    reset(); setNote(null);
    if (!file) return;
    setBusy(true);
    const sheet = await readSheet(file);
    if (sheet.error) { setBusy(false); setError(sheet.error); return; }
    const need = k.cols.filter((c) => c.required && !(key(c.name) in sheet.rows[0])).map((c) => c.name);
    if (need.length) { setBusy(false); setMissing(need); setFileName(file.name); return; }
    // Rows already saved, and rows repeated inside the file, are skipped rather than saved twice.
    const { data: old, error: e } = await fetchAll<Record<string, unknown>>((a, b) => supabase().from(k.table).select(k.existing).order('id').range(a, b));
    setBusy(false);
    if (e) { setError(e.message); return; }
    const seen = new Set(old.map(k.same));
    setFileName(file.name);
    setRows(sheet.rows.map((r, i) => {
      const text = k.cols.slice(0, 4).map((c) => r[key(c.name)] ?? '').join(' · ').slice(0, 90);
      const result = k.check(r);
      if (typeof result === 'string') return { line: i + 2, values: null, problem: result, text };
      const id = k.same(result);
      if (seen.has(id)) return { line: i + 2, values: null, problem: 'Already saved, or repeated in this file.', text };
      seen.add(id);
      return { line: i + 2, values: result, problem: null, text };
    }));
  }

  async function save() {
    if (!ids || good.length === 0) return;
    setBusy(true); setError(null);
    const db = supabase();
    let done = 0;
    for (let i = 0; i < good.length; i += 200) {
      const batch = good.slice(i, i + 200).map((r) => ({
        ...r.values, company_id: ids.company,
        ...(kind === 'hybrids' ? {} : { created_by: ids.user }),
        ...(kind === 'organisers' ? { id: crypto.randomUUID() } : {}),
      }));
      const { error: e } = await db.from(k.table).insert(batch);
      if (e) { setBusy(false); setError(`${done} rows saved, then it stopped. ${e.message.includes('duplicate') ? 'A row is already saved.' : e.message}`); return; }
      done += batch.length;
    }
    setBusy(false); reset(); setNote(`${done} ${done === 1 ? 'row' : 'rows'} saved.`);
  }

  function template() {
    const header = Object.fromEntries(k.cols.map((c) => [c.name, '']));
    const url = URL.createObjectURL(new Blob([toXlsx([header], k.label) as BlobPart], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }));
    const a = document.createElement('a'); a.href = url; a.download = `cropgrowth-${kind.replace('_', '-')}-template.xlsx`; a.click(); URL.revokeObjectURL(url);
  }

  return (
    <>
      <h1>Import</h1>
      <span className="hint">Bring in your old Excel records.</span>
      {!canEdit && <span className="err"><Icon name="lock" />Only owners and admins can import.</span>}
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {note && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />{note}</span>}

      <div className="card row">
        <label style={{ flex: '1 1 220px' }}>What to import
          <select value={kind} onChange={(e) => { setKind(e.target.value); reset(); setNote(null); }}>
            {Object.entries(KINDS).map(([id, v]) => <option key={id} value={id}>{v.label}</option>)}
          </select>
        </label>
        <button type="button" className="btn ghost" onClick={template}><Icon name="down" />Get the template</button>
        <label style={{ flex: '2 1 260px' }}>Your file (.xlsx or .csv)
          <input key={kind + (note ?? '')} type="file" accept=".xlsx,.csv" disabled={!canEdit || busy} style={{ paddingTop: 9 }} onChange={(e) => pick(e.target.files?.[0])} />
        </label>
      </div>
      <span className="hint">Row 1 holds the column names. Up to 5,000 rows.</span>

      <div className="tablebox">
        <table>
          <thead><tr><th>Column</th><th>Needed</th><th>What goes in</th><th>Example</th></tr></thead>
          <tbody>{k.cols.map((c) => <tr key={c.name}><td>{c.name}</td><td>{c.required ? 'Yes' : 'No'}</td><td>{c.hint}</td><td>{c.example}</td></tr>)}</tbody>
        </table>
      </div>

      {missing.length > 0 && <span className="err"><Icon name="alert" />{fileName} has no column named {missing.join(', ')}.</span>}
      {rows.length > 0 && (
        <>
          <h2><Icon name="list" size={16} />{fileName}</h2>
          <div className="row">
            <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />{good.length} {good.length === 1 ? 'row' : 'rows'} ready</span>
            {bad.length > 0 && <span className="tag" style={{ color: 'var(--warn)' }}><Icon name="alert" />{bad.length} {bad.length === 1 ? 'row' : 'rows'} will be skipped</span>}
            <button className="btn" disabled={busy || good.length === 0 || !ids} onClick={save}><Icon name="up" />Import {good.length} {good.length === 1 ? 'row' : 'rows'}</button>
            <button className="btn ghost" disabled={busy} onClick={reset}><Icon name="x" />Cancel</button>
          </div>
          {bad.length > 0 && (
            <div className="tablebox">
              <table>
                <thead><tr><th>Excel row</th><th>Starts with</th><th>Problem</th></tr></thead>
                <tbody>{bad.slice(0, 100).map((r) => <tr key={r.line}><td>{r.line}</td><td>{r.text}</td><td>{r.problem}</td></tr>)}</tbody>
              </table>
            </div>
          )}
          {bad.length > 100 && <span className="hint">First 100 problems shown.</span>}
        </>
      )}
      <span className="hint">Growers are added on the phone. Each one must give consent.</span>
    </>
  );
}
