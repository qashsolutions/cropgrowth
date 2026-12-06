'use client';
import { useEffect, useMemo, useState } from 'react';
import { Icon } from '@/components/Icon';
import { Bars, fmt } from '@/components/Bars';
import { supabase } from '@/lib/supabase';
import { fetchAll } from '@/lib/fetchAll';
import { toXlsx } from '@/lib/xlsx';
import { saveFile, XLSX_TYPE } from '@/lib/download';
import { CROP_LABEL } from '@/lib/defaults';
import { allGroupKeys, buildRows, groupTotals, LEVEL_LABEL, stageLabel, type Level, type OutLot, type SortBy } from '@/lib/outlook';

const GROUPS: Level[] = ['officers', 'state', 'crop', 'organiser'];
const SORTS: [SortBy, string][] = [['area', 'Largest area'], ['harvest', 'Nearest harvest'], ['day', 'Longest in the field'], ['name', 'Name']];
const STAGES = ['Not planted', 'Nursery', 'Sowing', 'Vegetative', 'Crossing', 'Pre-harvest', 'Harvest', 'Past harvest', 'Closed'];
const cropLabel = (c: string) => CROP_LABEL[c] ?? c;

// The owner's view of the whole company: every lot, grouped by officer, state, crop or organiser,
// with organisers and growers beneath. Search, sort, open and close. Numbers come from the server.
export default function Overview() {
  const [lots, setLots] = useState<OutLot[]>([]);
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [first, setFirst] = useState<Level>('officers');
  const [sortBy, setSortBy] = useState<SortBy>('area');
  const [query, setQuery] = useState('');
  const [open, setOpen] = useState<Set<string>>(new Set());

  useEffect(() => {
    fetchAll<OutLot>((a, b) => supabase().rpc('company_outlook').order('id').range(a, b)).then(({ data, error: e }) => {
      if (e) setError(e.message);
      setLots(data); setLoaded(true);
    });
  }, []);

  const { rows, shown } = useMemo(() => buildRows(lots, { first, sortBy, query, open, cropLabel }), [lots, first, sortBy, query, open]);
  const unit = lots[0]?.area_unit ?? 'acre';
  const totals = useMemo(() => groupTotals(shown, first, cropLabel), [shown, first]);
  const count = (f: (l: OutLot) => string) => new Set(shown.map(f)).size;
  const soon = shown.filter((l) => l.days_to_harvest !== null && l.days_to_harvest >= 0 && l.days_to_harvest <= 30).length;
  const toggle = (key: string) => setOpen((s) => { const n = new Set(s); if (n.has(key)) n.delete(key); else n.add(key); return n; });

  const stat = (label: string, value: string, icon: string) => (
    <div className="card" style={{ flex: '1 1 150px', display: 'flex', flexDirection: 'column', gap: 4 }}>
      <span className="hint" style={{ display: 'flex', alignItems: 'center', gap: 6 }}><Icon name={icon} size={16} />{label}</span>
      <span style={{ fontSize: 26, fontWeight: 600 }}>{value}</span>
    </div>
  );

  function download() {
    saveFile(toXlsx(shown.map((l) => ({
      'State': l.state, 'District': l.district, 'Field officer': l.officers, 'Organiser': l.organiser, 'Grower': l.grower, 'Village': l.village, 'Plot': l.plot,
      'Lot': l.lot_code, 'Crop': cropLabel(l.crop), 'Hybrid': l.hybrid, [`Area (${unit}s)`]: l.area, 'Crop state': stageLabel(l.stage),
      'Days since planting': l.day_no, 'Days to harvest': l.days_to_harvest, 'Harvest from': l.harvest_from, 'Harvest to': l.harvest_to, 'Projected kg': l.projected_kg,
    })), 'Overview') as BlobPart, XLSX_TYPE, 'overview.xlsx');
  }

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <h1>Overview</h1>
        <div className="row noprint">
          <button className="btn ghost" disabled={shown.length === 0} onClick={download}><Icon name="down" />Excel</button>
          <button className="btn ghost" onClick={() => window.print()}><Icon name="down" />Print or save PDF</button>
        </div>
      </div>
      <span className="hint">Every lot, by officer, state, crop or organiser.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {loaded && lots.length === 0 && <span className="hint">No lots yet. This fills in as officers sync.</span>}

      <div className="row" style={{ alignItems: 'stretch' }}>
        {stat('Lots', String(shown.length), 'leaf')}
        {stat(`Area (${unit}s)`, fmt(shown.reduce((a, l) => a + (Number(l.area) || 0), 0)) || '0', 'pin')}
        {stat('Growers', String(count((l) => `${l.grower}|${l.village}`)), 'user')}
        {stat('Field officers', String(count((l) => l.officers)), 'user')}
        {stat('States', String(count((l) => l.state)), 'building')}
        {stat('Harvest in 30 days', String(soon), 'cal')}
      </div>

      <div className="card row noprint" style={{ alignItems: 'flex-end' }}>
        <label style={{ flex: '3 1 260px' }}>Search
          <input type="search" value={query} maxLength={60} placeholder="Name, village, crop, lot" onChange={(e) => setQuery(e.target.value)} />
        </label>
        <label style={{ flex: '1 1 170px' }}>Group by
          <select value={first} onChange={(e) => { setFirst(e.target.value as Level); setOpen(new Set()); }}>{GROUPS.map((g) => <option key={g} value={g}>{LEVEL_LABEL[g]}</option>)}</select>
        </label>
        <label style={{ flex: '1 1 190px' }}>Sort by
          <select value={sortBy} onChange={(e) => setSortBy(e.target.value as SortBy)}>{SORTS.map(([k, t]) => <option key={k} value={k}>{t}</option>)}</select>
        </label>
        <button className="btn ghost" onClick={() => setOpen(new Set(allGroupKeys(lots, first, cropLabel)))}><Icon name="plus" />Open all</button>
        <button className="btn ghost" onClick={() => setOpen(new Set())}><Icon name="x" />Close all</button>
      </div>

      <div className="row" style={{ alignItems: 'stretch' }}>
        <Bars title={`Area by ${LEVEL_LABEL[first].toLowerCase()}`} unit={`${unit}s`} series={['Area']} groups={totals.map((t) => ({ label: t.label, values: [t.area] }))} max={8} />
        <Bars title="Lots by crop state" unit="lots" series={['Lots']} groups={STAGES.map((s) => ({ label: s, values: [shown.filter((l) => stageLabel(l.stage) === s).length] })).filter((g) => g.values[0] > 0)} />
      </div>

      <div className="tablebox">
        <table className="outlook">
          <thead><tr><th>{LEVEL_LABEL[first]}, then officer, organiser, grower, lot</th><th>Lots</th><th>Growers</th><th>Area ({unit}s)</th><th>Crop state</th><th>Since planting</th><th>Harvest</th></tr></thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.key} className={r.isGroup ? `g d${r.depth}` : 'l'}>
                <td style={{ paddingLeft: 12 + r.depth * 22 }}>
                  {r.isGroup ? (
                    <button className="node" aria-expanded={r.open} onClick={() => toggle(r.key)}>
                      <Icon name={r.open ? 'open' : 'right'} size={16} /><span className="mk-tag">{r.level}</span><strong>{r.label}</strong>{r.sub && <span className="hint">{r.sub}</span>}
                    </button>
                  ) : (
                    <span className="node"><Icon name="leaf" size={16} /><strong>{r.label}</strong><span className="hint">{r.sub}</span></span>
                  )}
                </td>
                <td>{r.isGroup ? r.lots : ''}</td>
                <td>{r.isGroup ? r.growers : ''}</td>
                <td>
                  <span className="areacell">{fmt(r.area) || '0'}{r.isGroup && <i aria-hidden="true"><b style={{ width: `${r.share}%` }} /></i>}</span>
                </td>
                <td>{r.stage}{r.progress !== null && <i className="season" aria-hidden="true" title={`${r.progress}% of the season`}><b style={{ width: `${r.progress}%` }} /></i>}</td>
                <td>{r.day}</td>
                <td>{r.soon ? <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="cal" size={16} />{r.harvest}</span> : r.harvest}</td>
              </tr>
            ))}
            {loaded && rows.length === 0 && <tr><td colSpan={7} className="hint">{lots.length === 0 ? 'No lots yet.' : 'Nothing matches. Try fewer words.'}</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">The blue bar shows how far through its season a lot is.</span>
    </>
  );
}
