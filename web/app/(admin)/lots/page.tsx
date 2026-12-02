'use client';
import { useEffect, useMemo, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { useAccess } from '@/lib/access-context';
import { CROP_LABEL, STAGE_LABEL } from '@/lib/defaults';

type Row = {
  id: string; lot_code: string; grower: string; plot: string; state: string; district: string; officers: string; organiser: string;
  crop: string; hybrid: string; season: string; year: number; status: string; day_no: number | null; stage: string;
  last_visit: string | null; next_due: string; days_late: number; fruit_set: number | null; open_flags: number;
};
type Key = 'state' | 'officers' | 'organiser' | 'crop' | 'stage';
type Node = { key: string; label: string; rows: Row[]; children: Node[] };

const STAGE: Record<string, string> = { ...STAGE_LABEL, registration: 'Registration', nursery: 'Nursery', 'past harvest': 'Past harvest' };
const STAGE_ORDER = ['registration', 'nursery', 'vegetative', 'crossing', 'preharvest', 'harvest', 'past harvest'];
const LEVEL: Record<Key, { title: string; icon: string; label: (v: string) => string }> = {
  state: { title: 'State', icon: 'pin', label: (v) => v },
  officers: { title: 'Officer', icon: 'user', label: (v) => v.split(', ').map((e) => e.split('@')[0]).join(', ') },
  organiser: { title: 'Organiser', icon: 'building', label: (v) => v },
  crop: { title: 'Crop', icon: 'leaf', label: (v) => CROP_LABEL[v] ?? v },
  stage: { title: 'Stage', icon: 'clock', label: (v) => STAGE[v] ?? v },
};
const day = (iso: string) => new Date(`${iso}T00:00:00`).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short' });

function group(rows: Row[], keys: Key[], path = ''): Node[] {
  if (keys.length === 0) return [];
  const [k, ...rest] = keys;
  const map = new Map<string, Row[]>();
  for (const r of rows) map.set(r[k], [...(map.get(r[k]) ?? []), r]);
  const names = [...map.keys()].sort((a, b) => (k === 'stage' ? STAGE_ORDER.indexOf(a) - STAGE_ORDER.indexOf(b) : a.localeCompare(b)));
  return names.map((n) => ({ key: `${path}/${n}`, label: LEVEL[k].label(n), rows: map.get(n)!, children: group(map.get(n)!, rest, `${path}/${n}`) }));
}
const late = (rows: Row[]) => rows.filter((r) => r.days_late > 0).length;
const flagged = (rows: Row[]) => rows.filter((r) => r.open_flags > 0).length;
const growersIn = (rows: Row[]) => new Set(rows.map((r) => `${r.grower}|${r.district}`)).size;

export default function Lots() {
  const access = useAccess();
  const officer = access?.role === 'officer';
  const keys: Key[] = officer ? ['crop', 'stage'] : ['state', 'officers', 'organiser', 'crop', 'stage'];
  const [rows, setRows] = useState<Row[]>([]);
  const [season, setSeason] = useState('All');
  const [picked, setPicked] = useState<{ key: string; label: string } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loaded, setLoaded] = useState(false);

  useEffect(() => {
    supabase().rpc('lot_overview_team').then(({ data, error: e }) => {
      if (e) setError(e.message); else setRows((data as Row[]) ?? []);
      setLoaded(true);
    });
  }, []);

  const seasons = useMemo(() => [...new Set(rows.map((r) => `${r.season} ${r.year}`))], [rows]);
  const inSeason = useMemo(() => rows.filter((r) => season === 'All' || `${r.season} ${r.year}` === season), [rows, season]);
  const tree = useMemo(() => group(inSeason, keys), [inSeason, officer]); // eslint-disable-line react-hooks/exhaustive-deps
  const pathOf = (r: Row) => keys.map((k) => `/${r[k]}`).join('');
  const shown = picked ? inSeason.filter((r) => pathOf(r).startsWith(picked.key)) : inSeason;

  const counts = (rs: Row[]) => (
    <>
      <span>{growersIn(rs)}</span>
      <span>{rs.length}</span>
      <span className={late(rs) ? 'warn' : ''}>{late(rs)}</span>
      <span className={flagged(rs) ? 'warn' : ''}>{flagged(rs)}</span>
    </>
  );
  const render = (nodes: Node[], depth: number): React.ReactNode => nodes.map((n) => {
    const k = keys[depth];
    const name = <span className="name"><Icon name={LEVEL[k].icon} size={16} />{n.label}</span>;
    if (n.children.length === 0) {
      return (
        <button key={n.key} type="button" className={`leaf${picked?.key === n.key ? ' on' : ''}`}
          onClick={() => setPicked(picked?.key === n.key ? null : { key: n.key, label: n.key.slice(1).split('/').map((v, i) => LEVEL[keys[i]].label(v)).join(' · ') })}>
          {name}{counts(n.rows)}
        </button>
      );
    }
    return (
      <details key={n.key} className={`l${depth}`} open={depth === 0}>
        <summary>{name}{counts(n.rows)}</summary>
        {render(n.children, depth + 1)}
      </details>
    );
  });

  const stat = (label: string, n: number, icon: string, warn: boolean) => (
    <div className="card" style={{ flex: '1 1 160px', display: 'flex', flexDirection: 'column', gap: 4 }}>
      <span className="hint" style={{ display: 'flex', alignItems: 'center', gap: 6 }}><Icon name={icon} size={16} />{label}</span>
      <span style={{ fontSize: 28, fontWeight: 600, color: warn && n > 0 ? 'var(--warn)' : 'var(--ink)' }}>{n}</span>
    </div>
  );

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between', alignItems: 'flex-end' }}>
        <h1>{officer ? 'My lots' : 'Team and lots'}</h1>
        <label style={{ flex: '0 1 200px' }}>Season
          <select value={season} onChange={(e) => { setSeason(e.target.value); setPicked(null); }}><option>All</option>{seasons.map((s) => <option key={s}>{s}</option>)}</select>
        </label>
      </div>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      <div className="row" style={{ alignItems: 'stretch' }}>
        {!officer && stat('Officers', new Set(inSeason.flatMap((r) => r.officers.split(', '))).size, 'user', false)}
        {!officer && stat('Organisers', new Set(inSeason.map((r) => r.organiser).filter((o) => o !== 'No organiser')).size, 'building', false)}
        {stat('Growers', growersIn(inSeason), 'pin', false)}
        {stat('Active lots', inSeason.filter((r) => r.status === 'active').length, 'leaf', false)}
        {stat('Late visits', late(inSeason), 'alert', true)}
        {stat('Flagged', flagged(inSeason), 'flag', true)}
      </div>

      <h2><Icon name="list" size={16} />{keys.map((k) => LEVEL[k].title).join(', then ')}</h2>
      <div className={`tablebox tree${officer ? ' two' : ''}`}>
        <div className="head"><span>Group</span><span>Growers</span><span>Lots</span><span>Late</span><span>Flagged</span></div>
        {render(tree, 0)}
        {loaded && tree.length === 0 && <div className="hint" style={{ padding: 14 }}>{officer ? 'No lots yet. They appear once your phone is linked.' : 'No lots yet. Officers add them in the phone app.'}</div>}
      </div>
      <span className="hint">Pick a stage to list its lots.</span>

      <h2><Icon name="leaf" size={16} />{picked ? picked.label : 'All lots'}
        {picked && <button className="btn ghost" style={{ minHeight: 32, marginLeft: 8 }} onClick={() => setPicked(null)}><Icon name="x" size={14} />Show all</button>}
      </h2>
      <div className="tablebox">
        <table>
          <thead><tr><th>Lot</th><th>Grower</th>{!officer && <th>Officer</th>}{!officer && <th>Organiser</th>}<th>Crop</th><th>Stage</th><th>Day</th><th>Fruit set</th><th>Next visit</th><th>Flags</th></tr></thead>
          <tbody>
            {shown.map((r) => (
              <tr key={r.id}>
                <td>{r.lot_code}</td>
                <td>{r.grower} · {r.plot} · {r.district}</td>
                {!officer && <td>{LEVEL.officers.label(r.officers)}</td>}
                {!officer && <td>{r.organiser}</td>}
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
            {loaded && shown.length === 0 && <tr><td colSpan={10} className="hint">No lots here.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Most late first. Dates use India time.</span>
    </>
  );
}
