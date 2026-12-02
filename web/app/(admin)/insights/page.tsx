'use client';
import { useEffect, useMemo, useState } from 'react';
import { Icon } from '@/components/Icon';
import { Bars, fmt, type Group } from '@/components/Bars';
import { supabase } from '@/lib/supabase';
import { fetchAll } from '@/lib/fetchAll';
import { toXlsx } from '@/lib/xlsx';
import { CROP_LABEL } from '@/lib/defaults';

type Lot = {
  id: string; lot_code: string; season: string; year: number; crop: string; hybrid_id: string; hybrid: string; grower: string; state: string; status: string;
  day0: string | null; contracted_area: number | null; declared_area: number | null; walked_area_m2: number | null;
  expected_kg: number | null; estimate_kg: number | null; received_kg: number | null; fruit_set: number | null;
  projected_kg: number | null; basis: string | null; crossing_from: string | null; preharvest_from: string | null; harvest_from: string | null; harvest_to: string | null;
};
type Target = { season: string; year: number; hybrid_id: string; target_area: number | null; target_seed_kg: number | null };
type Past = { season: string; year: number; crop: string; expected_kg: number | null; received_kg: number | null };

// Rule R12: square metres in one unit of area.
const M2: Record<string, number> = { acre: 4046.8564224, gunta: 101.17141056, cent: 40.468564224, hectare: 10000 };
const BASIS: Record<string, string> = { received: 'Seed received', estimate: 'Officer estimate', history: 'Past ratio', expected: 'Expected yield' };
const sum = (xs: (number | null | undefined)[]) => xs.reduce<number>((a, b) => a + (b ?? 0), 0);
const indiaToday = () => new Date(Date.now() + 5.5 * 3600 * 1000).toISOString().slice(0, 10);
const addDays = (d: string, n: number) => new Date(Date.parse(`${d}T00:00:00Z`) + n * 86400000).toISOString().slice(0, 10);
const show = (d: string) => new Date(`${d}T00:00:00Z`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', timeZone: 'UTC' });

function stageOf(l: Lot, today: string): string {
  if (l.status !== 'active') return 'Closed';
  if (!l.day0 || !l.crossing_from || !l.preharvest_from || !l.harvest_from || !l.harvest_to) return 'Not planted';
  if (today < l.crossing_from) return 'Vegetative';
  if (today < l.preharvest_from) return 'Crossing';
  if (today < l.harvest_from) return 'Pre-harvest';
  if (today <= l.harvest_to) return 'Harvest';
  return 'Past harvest';
}

// Targets, progress and a projection for owners and admins. Every number is a fixed sum (rules R12 to R15). No AI.
export default function Insights() {
  const [lots, setLots] = useState<Lot[]>([]);
  const [targets, setTargets] = useState<Target[]>([]);
  const [past, setPast] = useState<Past[]>([]);
  const [unit, setUnit] = useState('acre');
  const [season, setSeason] = useState('');
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const db = supabase();
    Promise.all([
      fetchAll<Lot>((a, b) => db.rpc('lot_projection').order('id').range(a, b)),
      db.from('production_targets').select('season,year,hybrid_id,target_area,target_seed_kg'),
      fetchAll<Past>((a, b) => db.from('past_results').select('season,year,crop,expected_kg,received_kg').order('id').range(a, b)),
      db.from('companies').select('area_unit').maybeSingle(),
    ]).then(([l, t, p, c]) => {
      const problem = l.error ?? t.error ?? p.error ?? c.error;
      if (problem) setError(problem.message);
      setLots(l.data); setTargets((t.data as Target[]) ?? []); setPast(p.data); setUnit(c.data?.area_unit ?? 'acre');
      setLoaded(true);
    });
  }, []);

  const today = indiaToday();
  const seasons = useMemo(() => {
    const all = [...lots, ...targets].map((r) => ({ label: `${r.season} ${r.year}`, year: r.year }));
    return [...new Map(all.map((s) => [s.label, s])).values()].sort((a, b) => b.year - a.year || a.label.localeCompare(b.label)).map((s) => s.label);
  }, [lots, targets]);
  const current = season || seasons[0] || '';
  const inSeason = useMemo(() => lots.filter((l) => `${l.season} ${l.year}` === current), [lots, current]);
  const seasonTargets = useMemo(() => targets.filter((t) => `${t.season} ${t.year}` === current), [targets, current]);

  // One line per hybrid: target, projected, received and area.
  const byHybrid = useMemo(() => {
    const map = new Map<string, { hybrid: string; crop: string; lots: number; targetKg: number | null; targetArea: number | null; projected: number; received: number; contracted: number; walked: number; walkedLots: number }>();
    const row = (id: string, hybrid: string, crop: string) => map.get(id) ?? map.set(id, { hybrid, crop, lots: 0, targetKg: null, targetArea: null, projected: 0, received: 0, contracted: 0, walked: 0, walkedLots: 0 }).get(id)!;
    for (const l of inSeason) {
      const r = row(l.hybrid_id, l.hybrid, l.crop);
      r.lots++; r.projected += l.projected_kg ?? 0; r.received += l.received_kg ?? 0; r.contracted += l.contracted_area ?? 0;
      if (l.walked_area_m2 !== null) { r.walked += l.walked_area_m2 / M2[unit]; r.walkedLots++; }
    }
    for (const t of seasonTargets) {
      const known = lots.find((l) => l.hybrid_id === t.hybrid_id);
      const r = row(t.hybrid_id, known?.hybrid ?? 'Hybrid with no lots', known?.crop ?? '');
      r.targetKg = t.target_seed_kg; r.targetArea = t.target_area;
    }
    return [...map.values()].sort((a, b) => Math.max(b.targetKg ?? 0, b.projected) - Math.max(a.targetKg ?? 0, a.projected));
  }, [inSeason, seasonTargets, lots, unit]);

  const targetKg = sum(byHybrid.map((h) => h.targetKg)), projected = sum(byHybrid.map((h) => h.projected)), received = sum(byHybrid.map((h) => h.received));
  const basisCount = (b: string) => inSeason.filter((l) => l.basis === b).length;

  const stages = ['Not planted', 'Vegetative', 'Crossing', 'Pre-harvest', 'Harvest', 'Past harvest', 'Closed'];
  const stageGroups: Group[] = stages.map((s) => ({ label: s, values: [inSeason.filter((l) => stageOf(l, today) === s).length] }));

  // Projected seed by the week its harvest starts, for the next 12 weeks. Lots with seed already in are left out.
  const weeks: Group[] = Array.from({ length: 12 }, (_, i) => {
    const from = addDays(today, i * 7), to = addDays(today, i * 7 + 6);
    return { label: show(from), values: [sum(lots.filter((l) => l.status === 'active' && l.received_kg === null && l.harvest_from && l.harvest_from >= from && l.harvest_from <= to).map((l) => l.projected_kg))] };
  });
  const soon = useMemo(() => lots.filter((l) => l.status === 'active').flatMap((l) => [
    { lot: l, what: 'Crossing starts', on: l.crossing_from }, { lot: l, what: 'Pre-harvest starts', on: l.preharvest_from }, { lot: l, what: 'Harvest starts', on: l.harvest_from },
  ]).filter((e): e is { lot: Lot; what: string; on: string } => !!e.on && e.on >= today && e.on <= addDays(today, 30)).sort((a, b) => a.on.localeCompare(b.on)), [lots, today]);

  // Past seasons, and the ratio rule R14 uses: seed received over seed expected, per crop.
  const pastGroups: Group[] = useMemo(() => {
    const map = new Map<string, { year: number; e: number; r: number }>();
    for (const p of past) { const k = `${p.season} ${p.year}`; const g = map.get(k) ?? map.set(k, { year: p.year, e: 0, r: 0 }).get(k)!; g.e += p.expected_kg ?? 0; g.r += p.received_kg ?? 0; }
    return [...map.entries()].sort((a, b) => a[1].year - b[1].year || a[0].localeCompare(b[0])).map(([label, g]) => ({ label, values: [g.e, g.r] }));
  }, [past]);
  const ratios = useMemo(() => {
    const map = new Map<string, { e: number; r: number; n: number }>();
    const add = (crop: string, e: number | null, r: number | null) => { if (!e || e <= 0 || r === null) return; const g = map.get(crop) ?? map.set(crop, { e: 0, r: 0, n: 0 }).get(crop)!; g.e += e; g.r += r; g.n++; };
    for (const p of past) add(p.crop, p.expected_kg, p.received_kg);
    for (const l of lots) add(l.crop, l.expected_kg, l.received_kg);
    return [...map.entries()].map(([crop, g]) => ({ crop, n: g.n, ratio: g.r / g.e })).sort((a, b) => b.n - a.n);
  }, [past, lots]);

  const stat = (label: string, value: string, icon: string, note = '') => (
    <div className="card" style={{ flex: '1 1 170px', display: 'flex', flexDirection: 'column', gap: 4 }}>
      <span className="hint" style={{ display: 'flex', alignItems: 'center', gap: 6 }}><Icon name={icon} size={16} />{label}</span>
      <span style={{ fontSize: 26, fontWeight: 600 }}>{value}</span>
      {note && <span className="hint">{note}</span>}
    </div>
  );

  function download() {
    const rows = inSeason.map((l) => ({
      'Lot': l.lot_code, 'Grower': l.grower, 'State': l.state, 'Crop': CROP_LABEL[l.crop] ?? l.crop, 'Hybrid': l.hybrid, 'Stage': stageOf(l, today), 'Day 0': l.day0,
      [`Contracted area (${unit}s)`]: l.contracted_area, [`Walked area (${unit}s)`]: l.walked_area_m2 === null ? null : Math.round(l.walked_area_m2 / M2[unit] * 100) / 100,
      'Expected kg': l.expected_kg, 'Officer estimate kg': l.estimate_kg, 'Received kg': l.received_kg, 'Fruit set %': l.fruit_set,
      'Projected kg': l.projected_kg, 'Projection uses': BASIS[l.basis ?? ''] ?? '', 'Crossing from': l.crossing_from, 'Harvest from': l.harvest_from, 'Harvest to': l.harvest_to,
    }));
    const url = URL.createObjectURL(new Blob([toXlsx(rows, 'Projection') as BlobPart], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }));
    const a = document.createElement('a'); a.href = url; a.download = `projection-${current.replace(' ', '-')}-${today}.xlsx`; a.click(); URL.revokeObjectURL(url);
  }

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <h1>Insights</h1>
        <div className="row noprint">
          <label style={{ flex: '0 1 180px' }}>Season
            <select value={current} onChange={(e) => setSeason(e.target.value)}>{seasons.length === 0 && <option value="">None yet</option>}{seasons.map((s) => <option key={s}>{s}</option>)}</select>
          </label>
          <button className="btn ghost" disabled={inSeason.length === 0} onClick={download}><Icon name="down" />Excel</button>
          <button className="btn ghost" onClick={() => window.print()}><Icon name="down" />Print or save PDF</button>
        </div>
      </div>
      <span className="hint">Projections use your own records. No AI.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {loaded && lots.length === 0 && targets.length === 0 && <span className="hint">No lots or targets yet. Charts fill in as officers sync.</span>}

      <div className="row" style={{ alignItems: 'stretch' }}>
        {stat('Target seed', targetKg ? `${fmt(targetKg)} kg` : 'Not set', 'target', targetKg ? '' : 'Set it on the Plan page.')}
        {stat('Projected seed', `${fmt(projected)} kg`, 'trend', targetKg ? `${Math.round(projected / targetKg * 100)}% of target` : '')}
        {stat('Seed received', `${fmt(received)} kg`, 'scale', targetKg ? `${Math.round(received / targetKg * 100)}% of target` : '')}
        {stat('Lots', String(inSeason.length), 'leaf', `${fmt(sum(inSeason.map((l) => l.contracted_area)))} ${unit}s contracted`)}
      </div>

      <div className="row" style={{ alignItems: 'stretch' }}>
        <Bars title="Seed by hybrid" unit="kg" series={['Target', 'Projected', 'Received']} groups={byHybrid.map((h) => ({ label: h.hybrid, values: [h.targetKg, h.projected, h.received] }))} max={8} />
        <Bars title="Area by hybrid" unit={`${unit}s`} series={['Target', 'Contracted', 'Walked']} groups={byHybrid.map((h) => ({ label: h.hybrid, values: [h.targetArea, h.contracted, Math.round(h.walked * 100) / 100] }))} max={8} />
      </div>
      <span className="hint">Walked area needs corners from the phone.</span>
      <div className="row" style={{ alignItems: 'stretch' }}>
        <Bars title="Lots by stage" unit="lots" series={['Lots']} groups={stageGroups} />
        <Bars title="Seed due, by harvest week" unit="kg" series={['Projected']} groups={weeks} max={12} />
      </div>

      <h2><Icon name="trend" size={16} />What each projection uses</h2>
      <div className="tablebox">
        <table>
          <thead><tr><th>Uses</th><th>Lots</th><th>How it works</th></tr></thead>
          <tbody>
            <tr><td>{BASIS.received}</td><td>{basisCount('received')}</td><td>Seed is in. This is the real weight.</td></tr>
            <tr><td>{BASIS.estimate}</td><td>{basisCount('estimate')}</td><td>The officer estimate at pre-harvest.</td></tr>
            <tr><td>{BASIS.history}</td><td>{basisCount('history')}</td><td>Expected yield times your past ratio.</td></tr>
            <tr><td>{BASIS.expected}</td><td>{basisCount('expected')}</td><td>Expected yield, as entered for the lot.</td></tr>
          </tbody>
        </table>
      </div>

      <h2><Icon name="cal" size={16} />Next 30 days</h2>
      <div className="tablebox">
        <table>
          <thead><tr><th>Date</th><th>What</th><th>Lot</th><th>Grower</th><th>Hybrid</th><th>Projected kg</th></tr></thead>
          <tbody>
            {soon.slice(0, 50).map((e, i) => <tr key={i}><td>{show(e.on)}</td><td>{e.what}</td><td>{e.lot.lot_code}</td><td>{e.lot.grower}</td><td>{e.lot.hybrid}</td><td>{fmt(e.lot.projected_kg)}</td></tr>)}
            {soon.length === 0 && <tr><td colSpan={6} className="hint">Nothing due in 30 days.</td></tr>}
          </tbody>
        </table>
      </div>
      {soon.length > 50 && <span className="hint">First 50 of {soon.length} shown. Excel has all.</span>}

      <h2><Icon name="clock" size={16} />Past seasons</h2>
      {past.length === 0 ? <span className="hint">No past results yet. Upload them on the Import page.</span> : (
        <div className="row" style={{ alignItems: 'stretch' }}>
          <Bars title="Past seasons" unit="kg" series={['Expected', 'Received']} groups={pastGroups} />
        </div>
      )}
      <div className="tablebox">
        <table>
          <thead><tr><th>Crop</th><th>Records</th><th>Past ratio</th><th>Used in projections</th></tr></thead>
          <tbody>
            {ratios.map((r) => <tr key={r.crop}><td>{CROP_LABEL[r.crop] ?? r.crop}</td><td>{r.n}</td><td>{r.ratio.toFixed(2)}</td><td>{r.n >= 3 ? <span className="tag"><Icon name="check" size={16} />Yes</span> : <span className="hint">Needs 3 records</span>}</td></tr>)}
            {ratios.length === 0 && <tr><td colSpan={4} className="hint">No finished lots yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Past ratio is seed received over seed expected.</span>
    </>
  );
}
