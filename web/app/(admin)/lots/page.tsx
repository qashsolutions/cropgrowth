'use client';
import { useEffect, useMemo, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { CROP_LABEL, STAGE_LABEL } from '@/lib/defaults';

type Row = {
  id: string; lot_code: string; grower: string; plot: string; state: string; crop: string; hybrid: string;
  season: string; year: number; status: string; day_no: number | null; stage: string; last_visit: string | null;
  next_due: string; days_late: number; fruit_set: number | null; crop_condition: string | null; open_flags: number;
};

const STAGE: Record<string, string> = { ...STAGE_LABEL, registration: 'Registration', nursery: 'Nursery', 'past harvest': 'Past harvest' };
const day = (iso: string) => new Date(`${iso}T00:00:00`).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short' });

export default function Lots() {
  const [rows, setRows] = useState<Row[]>([]);
  const [season, setSeason] = useState('All');
  const [state, setState] = useState('All');
  const [crop, setCrop] = useState('All');
  const [error, setError] = useState<string | null>(null);
  const [loaded, setLoaded] = useState(false);

  useEffect(() => {
    supabase().rpc('lot_board').then(({ data, error: e }) => {
      if (e) setError(e.message); else setRows((data as Row[]) ?? []);
      setLoaded(true);
    });
  }, []);

  const seasons = useMemo(() => [...new Set(rows.map((r) => `${r.season} ${r.year}`))], [rows]);
  const states = useMemo(() => [...new Set(rows.map((r) => r.state))].sort(), [rows]);
  const shown = rows.filter((r) =>
    (season === 'All' || `${r.season} ${r.year}` === season) && (state === 'All' || r.state === state) && (crop === 'All' || r.crop === crop));
  const active = shown.filter((r) => r.status === 'active').length;
  const late = shown.filter((r) => r.days_late > 0).length;
  const flagged = shown.filter((r) => r.open_flags > 0).length;

  const stat = (label: string, n: number, icon: string, warn: boolean) => (
    <div className="card" style={{ flex: '1 1 160px', display: 'flex', flexDirection: 'column', gap: 4 }}>
      <span className="hint" style={{ display: 'flex', alignItems: 'center', gap: 6 }}><Icon name={icon} size={16} />{label}</span>
      <span style={{ fontSize: 28, fontWeight: 600, color: warn && n > 0 ? 'var(--warn)' : 'var(--ink)' }}>{n}</span>
    </div>
  );

  return (
    <>
      <h1>Lots</h1>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      <div className="row" style={{ alignItems: 'stretch' }}>
        {stat('Active lots', active, 'leaf', false)}
        {stat('Late visits', late, 'alert', true)}
        {stat('Flagged', flagged, 'flag', true)}
      </div>
      <div className="row">
        <label style={{ flex: '1 1 160px' }}>Season
          <select value={season} onChange={(e) => setSeason(e.target.value)}><option>All</option>{seasons.map((s) => <option key={s}>{s}</option>)}</select>
        </label>
        <label style={{ flex: '1 1 160px' }}>State
          <select value={state} onChange={(e) => setState(e.target.value)}><option>All</option>{states.map((s) => <option key={s}>{s}</option>)}</select>
        </label>
        <label style={{ flex: '1 1 160px' }}>Crop
          <select value={crop} onChange={(e) => setCrop(e.target.value)}>
            <option>All</option>{Object.entries(CROP_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
      </div>
      <div className="tablebox">
        <table>
          <thead><tr><th>Lot</th><th>Grower</th><th>Crop</th><th>Stage</th><th>Day</th><th>Fruit set</th><th>Next visit</th><th>Flags</th></tr></thead>
          <tbody>
            {shown.map((r) => (
              <tr key={r.id}>
                <td>{r.lot_code}</td>
                <td>{r.grower} · {r.plot}</td>
                <td>{CROP_LABEL[r.crop] ?? r.crop} · {r.hybrid}</td>
                <td>{STAGE[r.stage] ?? r.stage}</td>
                <td>{r.day_no ?? ''}</td>
                <td>{r.fruit_set === null ? '' : `${r.fruit_set}%`}</td>
                <td>{r.days_late > 0
                  ? <span className="tag" style={{ color: 'var(--warn)' }}><Icon name="alert" size={16} />{r.days_late} {r.days_late === 1 ? 'day' : 'days'} late</span>
                  : day(r.next_due)}</td>
                <td>{r.open_flags > 0 ? <span className="tag" style={{ color: 'var(--warn)' }}><Icon name="flag" size={16} />{r.open_flags}</span> : ''}</td>
              </tr>
            ))}
            {loaded && shown.length === 0 && <tr><td colSpan={8} className="hint">No lots yet. Officers add them in the phone app.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Latest visits first by lateness. Dates use India time.</span>
    </>
  );
}
