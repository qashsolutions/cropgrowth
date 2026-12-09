'use client';
import type React from 'react';
import { useMemo, useState } from 'react';
import Link from 'next/link';
import { Icon } from '@/components/Icon';
import { fmt } from '@/components/Bars';
import { IndiaMap } from '@/components/IndiaMap';
import { pathTo } from '@/lib/tree';
import {
  cropName, facts, kids, KIDS_LABEL, KIND_LABEL, lotsUnder, needs, sampleLots, STAGE_COLOUR, STAGE_NAME, STAGE_ORDER, title,
  type Facts, type Need, type Step, type TreeLot,
} from '@/lib/tree';

const GREEN = '#1F6B3A', AMBER = '#9A5B00', RED = '#B3261E';
const ROOT: Step = { kind: 'company', id: 'company' };
const many = (n: number, one: string, more: string) => `${n} ${n === 1 ? one : more}`;
const kg = (n: number) => `${fmt(Math.round(n * 10) / 10) || '0'} kg`;
const qColour = (q: number | null) => (q === null ? 'var(--mut)' : q < 50 ? RED : q < 75 ? AMBER : 'var(--ink)');
const NEED_ICON: Record<Need['kind'], [string, string]> = { late: ['clock', RED], ask: ['mail', RED], away: ['pin', AMBER], flag: ['flag', AMBER], sync: ['sync', AMBER] };

export function HomeView({ rows, company, state }: { rows: TreeLot[]; company: string; state: 'loading' | 'ready' | 'failed' }) {
  const [path, setPath] = useState<Step[]>([ROOT]);
  const [q, setQ] = useState('');
  const sample = state === 'ready' && rows.length === 0;
  const all = useMemo(() => (sample ? sampleLots() : rows), [sample, rows]);
  const name = sample ? 'Demo Seeds' : company;
  const here = path[path.length - 1];
  const lots = useMemo(() => lotsUnder(all, path), [all, path]);
  const F = useMemo(() => facts(lots), [lots]);
  const head = title(all, here, name);
  const list = useMemo(() => kids(all, path, name).filter((k) => !q.trim() || `${k.title} ${k.sub}`.toLowerCase().includes(q.trim().toLowerCase())), [all, path, name, q]);
  const todo = useMemo(() => needs(all, path), [all, path]);
  const go = (p: Step[]) => { setPath(p); setQ(''); window.scrollTo({ top: 0, behavior: 'smooth' }); };
  const unit = lots[0]?.area_unit ?? 'acre';

  if (state === 'loading') return <span className="hint">Loading</span>;

  return (
    <div className="hm">
      {state === 'failed' && <span className="err"><Icon name="alert" />The page could not load. Please refresh.</span>}
      {sample && <span className="hm-sample"><Icon name="alert" size={16} />Sample data. Your own shows once officers sync.</span>}

      {path.length > 1 && <nav className="hm-crumbs" aria-label="Where you are">
        {path.map((s, i) => (
          <span key={`${s.kind}${s.id}`} className="hm-crumb">
            {i > 0 && <Icon name="right" size={14} />}
            {i < path.length - 1
              ? <button type="button" onClick={() => go(path.slice(0, i + 1))}>{title(all, s, name).title}</button>
              : <strong>{title(all, s, name).title}</strong>}
          </span>
        ))}
      </nav>}

      <header className="hm-head">
        <div>
          <span className="hm-kind">{KIND_LABEL[here.kind]}</span>
          <h1>{head.title}</h1>
          <span className="hint">{head.sub}</span>
        </div>
        {path.length > 1 && <button type="button" className="btn ghost" onClick={() => go(path.slice(0, -1))}><Icon name="up" />Back up</button>}
      </header>

      <Band F={F} unit={unit} lot={here.kind === 'lot' ? lots[0] : null} needCount={todo.length} quiet={todo.filter((n) => n.kind === 'sync').length} />
      {here.kind !== 'lot' && F.byStage.length > 0 && (
        <div className="hm-key" aria-label="Stage colours">
          <span className="hm-lab">Stage colours</span>
          {F.byStage.map((s) => <span key={s.stage}><i style={{ background: STAGE_COLOUR[s.stage] }} />{STAGE_NAME[s.stage]} {s.lots}</span>)}
        </div>
      )}

      {here.kind === 'lot' && lots[0] ? <LotDetail l={lots[0]} map={<IndiaMap lots={lots} onOpen={() => undefined} />} /> : (
        <div className="hm-body">
          <section className="hm-kids" aria-label={KIDS_LABEL[here.kind]}>
            <IndiaMap lots={lots} onOpen={(l) => go(pathTo(l))} />
            <div className="hm-kids-head">
              <h2>{KIDS_LABEL[here.kind]} <span className="hint">({list.length})</span></h2>
              <input type="search" aria-label="Find in this list" placeholder="Find a name" value={q} maxLength={60} onChange={(e) => setQ(e.target.value)} />
            </div>
            <div className="hm-grid">
              {list.map((k) => (
                <button type="button" key={k.step.id} className="hm-card" onClick={() => go([...path, k.step])} onDoubleClick={() => go([...path, k.step])}>
                  <span className="hm-card-top">
                    <strong>{k.title}</strong>
                    {k.facts.needs > 0
                      ? <span className="hm-chip red"><Icon name="alert" size={14} />{k.facts.needs} to check</span>
                      : <span className="hm-chip green"><Icon name="check" size={14} />All fine</span>}
                  </span>
                  <span className="hint">{k.sub}</span>
                  <Strip F={k.facts} />
                  <span className="hm-mini">
                    <span><Icon name="pin" size={14} />{fmt(k.facts.area) || '0'} {unit}s</span>
                    <span><Icon name="cal" size={14} />{k.facts.active ? `${k.facts.onTime}/${k.facts.active} on time` : 'No visits due'}</span>
                    <span style={{ color: qColour(k.facts.quality) }}><Icon name="check" size={14} />{k.facts.quality === null ? 'Not rated' : `Quality ${k.facts.quality}`}</span>
                  </span>
                  <span className="hm-seed">
                    <span className="hm-bar"><b style={{ width: `${k.facts.target ? Math.min(100, (k.facts.received * 100) / k.facts.target) : 0}%` }} /></span>
                    <span className="hint">{kg(k.facts.received)} of {kg(k.facts.target)} seed</span>
                  </span>
                  <span className="hm-open">Open<Icon name="right" size={14} /></span>
                </button>
              ))}
              {list.length === 0 && <p className="hint">{q ? 'Nothing matches. Try fewer letters.' : 'Nothing here yet.'}</p>}
            </div>
          </section>

          <aside className="hm-needs card" aria-label="Needs you">
            <h2 style={{ color: todo.length ? RED : GREEN }}><Icon name={todo.length ? 'alert' : 'check'} />{todo.length ? 'Needs you' : 'Nothing needs you'}</h2>
            {todo.slice(0, 8).map((n, i) => (
              <button type="button" key={i} className="hm-need" onClick={() => go(n.path)}>
                <span style={{ color: NEED_ICON[n.kind][1] }}><Icon name={NEED_ICON[n.kind][0]} size={18} /></span>
                <span><strong>{n.title}</strong><br /><span className="hint">{n.sub}</span></span>
                <Icon name="right" size={14} />
              </button>
            ))}
            {todo.length > 8 && <span className="hint">And {todo.length - 8} more. Open a card to see them.</span>}
            {!todo.length && <span className="hint">No late visits, flags or open notes.</span>}
          </aside>
        </div>
      )}
    </div>
  );
}

// Five pictures that read the same at every level.
function Band({ F, unit, lot, needCount, quiet }: { F: Facts; unit: string; lot: TreeLot | null; needCount: number; quiet: number }) {
  const C = 2 * Math.PI * 26, frac = F.active ? F.onTime / F.active : 0;
  const seedPct = F.target ? Math.round((F.received * 100) / F.target) : 0;
  return (
    <div className="hm-band">
      <div className="hm-tile">
        <span className="hm-lab"><Icon name="leaf" size={16} />{lot ? 'Stage' : 'Season'}</span>
        <span className="hm-big">{lot ? STAGE_NAME[lot.stage] ?? lot.stage : F.topStage ? STAGE_NAME[F.topStage] : 'No lots'}</span>
        {lot ? <StepStrip stage={lot.stage} /> : <Strip F={F} />}
        <span className="hint">{lot ? (lot.day_no !== null ? `Day ${lot.day_no} since planting` : 'Not planted yet') : `${fmt(F.area) || '0'} ${unit}s in ${F.lots} ${F.lots === 1 ? 'lot' : 'lots'}`}</span>
        <span className="hint">{F.nextHarvest !== null ? `Harvest in ${F.nextHarvest} days` : 'No harvest ahead'}</span>
      </div>
      <div className="hm-tile">
        <span className="hm-lab"><Icon name="cal" size={16} />Visits on time</span>
        <div className="hm-ring">
          <svg width="64" height="64" viewBox="0 0 64 64" role="img" aria-label={`${F.onTime} of ${F.active} lots visited on time`}>
            <circle cx="32" cy="32" r="26" fill="none" stroke="#E6EAE3" strokeWidth="8" />
            <circle cx="32" cy="32" r="26" fill="none" stroke={F.late ? AMBER : GREEN} strokeWidth="8" strokeLinecap="round" strokeDasharray={`${(C * frac).toFixed(1)} ${C.toFixed(1)}`} transform="rotate(-90 32 32)" />
          </svg>
          <span className="hm-big">{F.active ? `${F.onTime}/${F.active}` : '0'}</span>
        </div>
        <span className="hm-chip" style={{ color: F.late ? RED : GREEN, background: F.late ? '#FBE9E7' : 'var(--soft)' }}><Icon name={F.late ? 'alert' : 'check'} size={14} />{F.late ? `${F.late} late` : 'None late'}</span>
        <span className="hint">{F.visits7} visits in 7 days{F.away7 ? `, ${F.away7} away from plot` : ''}</span>
      </div>
      <div className="hm-tile">
        <span className="hm-lab"><Icon name="scale" size={16} />Seed received</span>
        <span className="hm-big">{kg(F.received)}</span>
        <span className="hm-bar big"><b style={{ width: `${Math.min(100, seedPct)}%` }} /></span>
        <span className="hint">{F.target ? `${seedPct}% of ${kg(F.target)} expected` : 'No target set'}</span>
      </div>
      <div className="hm-tile">
        <span className="hm-lab"><Icon name="check" size={16} />Quality</span>
        <span className="hm-big" style={{ color: qColour(F.quality) }}>{F.quality === null ? 'Not rated' : `${F.quality}`}<small>{F.quality === null ? '' : ' of 100'}</small></span>
        <span className="hm-bar big"><b style={{ width: `${F.quality ?? 0}%`, background: F.quality === null ? 'transparent' : F.quality < 50 ? RED : F.quality < 75 ? AMBER : GREEN }} /></span>
        <span className="hint">{F.rated ? `Average picking score, ${F.rated} ${F.rated === 1 ? 'lot' : 'lots'}` : 'Shows after the first picking'}</span>
      </div>
      <div className={`hm-tile${needCount ? ' warn' : ''}`}>
        <span className="hm-lab"><Icon name="alert" size={16} />Needs you</span>
        <span className="hm-big" style={{ color: needCount ? RED : GREEN }}>{needCount}</span>
        <span className="hint">{F.late} late · {many(F.asks, 'note', 'notes')}</span>
        <span className="hint">{[F.flags ? many(F.flags, 'flag', 'flags') : '', F.away7 ? `${many(F.away7, 'check-in', 'check-ins')} away` : '', quiet ? `${many(quiet, 'officer', 'officers')} not synced` : ''].filter(Boolean).join(' · ')}</span>
      </div>
    </div>
  );
}

// Lots by stage, as one bar. Width is area. Light green is early, dark green is late in the season.
function Strip({ F }: { F: Facts }) {
  const total = F.byStage.reduce((a, s) => a + (s.area || s.lots), 0);
  return (
    <span className="hm-strip" role="img" aria-label={F.byStage.map((s) => `${STAGE_NAME[s.stage]}: ${s.lots}`).join(', ') || 'No lots'}>
      {F.byStage.map((s) => <i key={s.stage} title={`${STAGE_NAME[s.stage]}: ${s.lots} ${s.lots === 1 ? 'lot' : 'lots'}`} style={{ width: `${((s.area || s.lots) * 100) / (total || 1)}%`, background: STAGE_COLOUR[s.stage] }} />)}
    </span>
  );
}
function StepStrip({ stage }: { stage: string }) {
  const steps = STAGE_ORDER.slice(1, 8), at = steps.indexOf(stage);
  return (
    <span className="hm-strip steps" role="img" aria-label={`Step ${at + 1} of ${steps.length}`}>
      {steps.map((s, i) => <i key={s} title={STAGE_NAME[s] + (i === at ? ' (now)' : '')} style={{ width: `${100 / steps.length}%`, background: i <= at ? STAGE_COLOUR[s] : '#E6EAE3' }} />)}
    </span>
  );
}

function LotDetail({ l, map }: { l: TreeLot; map: React.ReactNode }) {
  const row = (icon: string, label: string, value: string, colour?: string) => (
    <div className="hm-row"><span><Icon name={icon} size={16} />{label}</span><strong style={colour ? { color: colour } : undefined}>{value}</strong></div>
  );
  return (
    <div className="hm-body">
      <div className="hm-kids">
      <section className="card hm-lot">
        <h2>This lot</h2>
        {row('leaf', 'Crop', `${cropName(l.crop)} · ${l.hybrid}`)}
        {row('pin', 'Plot', `${l.plot} · ${fmt(Number(l.area)) || '0'} ${l.area_unit}s · ${l.village}`)}
        {row('user', 'Field officer', l.officer)}
        {row('building', 'Organiser', l.organiser)}
        {row('cal', 'Last visit', l.last_visit ?? 'None yet')}
        {row('clock', 'Next visit due', l.next_due ?? 'Not set', l.days_late > 0 ? RED : undefined)}
        {row('pin', 'At the plot, last 7 days', `${l.on_site_7d} of ${l.visits_7d} visits`, l.visits_7d > l.on_site_7d ? AMBER : undefined)}
        {row('scale', 'Seed received', `${kg(Number(l.received_kg))} of ${kg(Number(l.target_kg) || 0)}`)}
        {row('check', 'Quality', l.quality === null ? 'Not rated yet' : `${l.quality} of 100, ${l.pickings} pickings`, qColour(l.quality))}
        {row('flag', 'Open flags', String(l.open_flags), l.open_flags ? AMBER : undefined)}
        {row('mail', 'Notes with no reply', String(l.open_asks), l.open_asks ? RED : undefined)}
        {row('pin', 'Plot pin', l.pin_lat != null && l.pin_lng != null ? `${Number(l.pin_lat).toFixed(4)}, ${Number(l.pin_lng).toFixed(4)}` : 'Not set')}
      </section>
      {map}
      </div>
      <aside className="card hm-needs">
        <h2><Icon name="list" />More on this lot</h2>
        <Link className="btn ghost" href="/lots" style={{ textDecoration: 'none' }}><Icon name="chart" />Visits and photos</Link>
        <Link className="btn ghost" href="/quality" style={{ textDecoration: 'none' }}><Icon name="check" />Picking ratings</Link>
        <Link className="btn ghost" href="/receipts" style={{ textDecoration: 'none' }}><Icon name="scale" />Seed receipts</Link>
        <span className="hint">Lot {l.lot_code}</span>
      </aside>
    </div>
  );
}
