// The admin Home page's tree: company, state, field officer, organiser, grower, lot.
// Every number comes from the server (company_tree). This file only groups, counts and adds up.

export type TreeLot = {
  id: string; lot_code: string; crop: string; hybrid: string; plot: string; state: string;
  officer_id: string | null; officer: string; organiser_id: string | null; organiser: string; organiser_village: string | null;
  grower_id: string; grower: string; village: string;
  area: number | null; area_unit: string; stage: string; day_no: number | null; days_late: number;
  days_to_harvest: number | null; progress_pct: number | null; last_visit: string | null; next_due: string | null;
  target_kg: number | null; received_kg: number; quality: number | null; pickings: number;
  visits_7d: number; on_site_7d: number; open_flags: number; open_asks: number; last_sync: string | null;
  pin_lat?: number | null; pin_lng?: number | null; // from lot_pins(): the plot's saved GPS point
};

export type Kind = 'company' | 'state' | 'officer' | 'organiser' | 'grower' | 'lot';
export type Step = { kind: Kind; id: string };
export const KIND_LABEL: Record<Kind, string> = { company: 'Company', state: 'State', officer: 'Field officer', organiser: 'Organiser', grower: 'Grower', lot: 'Lot' };
export const KIDS_LABEL: Record<Kind, string> = { company: 'States', state: 'Field officers', officer: 'Organisers', organiser: 'Growers', grower: 'Lots', lot: '' };
const NEXT: Record<Kind, Kind | null> = { company: 'state', state: 'officer', officer: 'organiser', organiser: 'grower', grower: 'lot', lot: null };

// Stages in season order. They share one green, light to dark.
export const STAGE_ORDER = ['registration', 'nursery', 'sowing', 'vegetative', 'crossing', 'preharvest', 'harvest', 'past harvest', 'closed'];
export const STAGE_NAME: Record<string, string> = { registration: 'Not planted', nursery: 'Nursery', sowing: 'Sowing', vegetative: 'Vegetative', crossing: 'Crossing', preharvest: 'Pre-harvest', harvest: 'Harvest', 'past harvest': 'Past harvest', closed: 'Closed' };
export const STAGE_COLOUR: Record<string, string> = { registration: '#E1E7DC', nursery: '#CFE3D1', sowing: '#BBD9BF', vegetative: '#A9CFAE', crossing: '#7FB887', preharvest: '#539C5E', harvest: '#2F7F3F', 'past harvest': '#1F6634', closed: '#17512B' };
const ACTIVE = new Set(['nursery', 'sowing', 'vegetative', 'crossing', 'preharvest', 'harvest']);

const idOf = (l: TreeLot, k: Kind): string =>
  k === 'state' ? l.state || 'No state' : k === 'officer' ? l.officer_id ?? 'none' : k === 'organiser' ? l.organiser_id ?? 'none' : k === 'grower' ? l.grower_id : k === 'lot' ? l.id : 'company';

export function lotsUnder(all: TreeLot[], path: Step[]): TreeLot[] {
  return all.filter((l) => path.every((s) => s.kind === 'company' || idOf(l, s.kind) === s.id));
}

export function title(all: TreeLot[], s: Step, company: string): { title: string; sub: string } {
  if (s.kind === 'company') return { title: company, sub: 'Every state, officer, organiser and grower.' };
  const l = all.find((x) => idOf(x, s.kind) === s.id);
  if (!l) return { title: s.id, sub: '' };
  if (s.kind === 'state') return { title: l.state || 'No state', sub: 'Field officers working here.' };
  if (s.kind === 'officer') return { title: l.officer, sub: lastSyncText(all.filter((x) => x.officer_id === l.officer_id)) };
  if (s.kind === 'organiser') return { title: l.organiser, sub: l.organiser_village ? `Village ${l.organiser_village}` : 'Growers with no organiser.' };
  if (s.kind === 'grower') return { title: l.grower, sub: `${l.village} · organiser ${l.organiser}` };
  return { title: `${l.lot_code} · ${l.hybrid}`, sub: `${l.grower} · ${l.plot}` };
}

export type Kid = { step: Step; title: string; sub: string; facts: Facts };
export function kids(all: TreeLot[], path: Step[], company: string): Kid[] {
  const here = path[path.length - 1], next = NEXT[here.kind];
  if (!next) return [];
  const mine = lotsUnder(all, path), groups = new Map<string, TreeLot[]>();
  mine.forEach((l) => { const k = idOf(l, next); groups.set(k, [...(groups.get(k) ?? []), l]); });
  return [...groups.entries()].map(([id, lots]) => {
    const step = { kind: next, id }, t = title(all, step, company), f = facts(lots);
    let sub = t.sub;
    if (next === 'state') sub = `${many(count(lots, (l) => l.officer_id ?? ''), 'officer', 'officers')} · ${many(count(lots, (l) => l.grower_id), 'grower', 'growers')}`;
    if (next === 'officer') sub = `${many(count(lots, (l) => l.organiser_id ?? ''), 'organiser', 'organisers')} · ${many(count(lots, (l) => l.grower_id), 'grower', 'growers')}`;
    if (next === 'organiser') sub = `${many(count(lots, (l) => l.grower_id), 'grower', 'growers')} · ${many(lots.length, 'lot', 'lots')}`;
    if (next === 'grower') sub = `${lots[0].village} · ${lots.length} ${lots.length === 1 ? 'lot' : 'lots'}`;
    if (next === 'lot') sub = `${cropName(lots[0].crop)} · ${lots[0].plot}`;
    return { step, title: t.title, sub, facts: f };
  }).sort((a, b) => b.facts.needs - a.facts.needs || b.facts.area - a.facts.area || a.title.localeCompare(b.title));
}

export type Facts = {
  lots: number; area: number; byStage: { stage: string; area: number; lots: number }[]; topStage: string | null; nextHarvest: number | null;
  active: number; onTime: number; late: number; visits7: number; away7: number;
  received: number; target: number; quality: number | null; rated: number; flags: number; asks: number; needs: number;
};
export function facts(lots: TreeLot[]): Facts {
  const area = sum(lots, (l) => Number(l.area) || 0);
  const byStage = STAGE_ORDER.map((s) => { const at = lots.filter((l) => l.stage === s); return { stage: s, area: sum(at, (l) => Number(l.area) || 0), lots: at.length }; }).filter((x) => x.lots > 0);
  const top = [...byStage].sort((a, b) => b.area - a.area || b.lots - a.lots)[0];
  const ahead = lots.map((l) => l.days_to_harvest).filter((d): d is number => d !== null && d >= 0).sort((a, b) => a - b);
  const active = lots.filter((l) => ACTIVE.has(l.stage)), late = active.filter((l) => l.days_late > 0).length;
  const rated = lots.filter((l) => l.quality !== null);
  const away7 = sum(lots, (l) => l.visits_7d - l.on_site_7d), flags = sum(lots, (l) => l.open_flags), asks = sum(lots, (l) => l.open_asks);
  return {
    lots: lots.length, area, byStage, topStage: top?.stage ?? null, nextHarvest: ahead.length ? ahead[0] : null,
    active: active.length, onTime: active.length - late, late, visits7: sum(lots, (l) => l.visits_7d), away7,
    received: sum(lots, (l) => Number(l.received_kg) || 0), target: sum(lots, (l) => Number(l.target_kg) || 0),
    quality: rated.length ? Math.round(sum(rated, (l) => Number(l.quality)) / rated.length) : null, rated: rated.length,
    flags, asks, needs: late + flags + asks + away7,
  };
}

// Things the admin should look at, worst first. Each one opens the lot or officer it is about.
export type Need = { kind: 'late' | 'flag' | 'ask' | 'away' | 'sync'; title: string; sub: string; path: Step[] };
export function needs(all: TreeLot[], path: Step[]): Need[] {
  const mine = lotsUnder(all, path), out: Need[] = [];
  const to = (l: TreeLot): Step[] => pathTo(l);
  mine.filter((l) => l.days_late > 0 && ACTIVE.has(l.stage)).sort((a, b) => b.days_late - a.days_late)
    .forEach((l) => out.push({ kind: 'late', title: `Visit ${l.days_late} ${l.days_late === 1 ? 'day' : 'days'} late`, sub: `${l.grower} · ${cropName(l.crop)} · ${l.officer}`, path: to(l) }));
  mine.filter((l) => l.open_asks > 0).forEach((l) => out.push({ kind: 'ask', title: `${l.open_asks} ${l.open_asks === 1 ? 'note has' : 'notes have'} no reply`, sub: `${l.grower} · ${l.officer}`, path: to(l) }));
  mine.filter((l) => l.visits_7d > l.on_site_7d).forEach((l) => out.push({ kind: 'away', title: 'Check-in away from the plot', sub: `${l.grower} · ${l.officer}`, path: to(l) }));
  // An officer whose phone has not synced for two days may have no signal, or may have stopped visiting.
  const seen = new Map<string, TreeLot[]>(); mine.forEach((l) => { if (l.officer_id) seen.set(l.officer_id, [...(seen.get(l.officer_id) ?? []), l]); });
  seen.forEach((ls) => { const t = ls.map((l) => l.last_sync).filter((x): x is string => !!x).sort().pop();
    if (t && Date.now() - new Date(t).getTime() > 48 * 3600000) out.push({ kind: 'sync', title: `${ls[0].officer} has not synced`, sub: lastSyncText(ls), path: pathTo(ls[0]).slice(0, 3) }); });
  mine.filter((l) => l.open_flags > 0).forEach((l) => out.push({ kind: 'flag', title: `${l.open_flags} open ${l.open_flags === 1 ? 'flag' : 'flags'}`, sub: `${l.grower} · ${cropName(l.crop)}`, path: to(l) }));
  // Officers who have gone quiet come first: nothing else from them is fresh.
  return [...out.filter((n) => n.kind === 'sync'), ...out.filter((n) => n.kind !== 'sync')];
}

export function pathTo(l: TreeLot): Step[] {
  return [{ kind: 'company', id: 'company' }, { kind: 'state', id: idOf(l, 'state') }, { kind: 'officer', id: idOf(l, 'officer') },
    { kind: 'organiser', id: idOf(l, 'organiser') }, { kind: 'grower', id: l.grower_id }, { kind: 'lot', id: l.id }];
}

export function lastSyncText(lots: TreeLot[]): string {
  const t = lots.map((l) => l.last_sync).filter((x): x is string => !!x).sort().pop();
  if (!t) return 'Has not synced yet.';
  const h = Math.round((Date.now() - new Date(t).getTime()) / 3600000);
  return h < 1 ? 'Synced in the last hour.' : h < 48 ? `Last synced ${h} hours ago.` : `Last synced ${Math.round(h / 24)} days ago.`;
}

export const CROP_NAME: Record<string, string> = { tomato: 'Tomato', chilli: 'Chilli', okra: 'Okra', watermelon: 'Watermelon', cucumber: 'Cucumber', bitter_gourd: 'Bitter gourd', ridge_gourd: 'Ridge gourd', snake_gourd: 'Snake gourd', onion: 'Onion', capsicum: 'Capsicum', sweet_corn: 'Sweet corn' };
export const cropName = (c: string) => CROP_NAME[c] ?? c;
const many = (n: number, one: string, more: string) => `${n} ${n === 1 ? one : more}`;
const sum = <T,>(xs: T[], f: (x: T) => number) => xs.reduce((a, x) => a + f(x), 0);
const count = <T,>(xs: T[], f: (x: T) => string) => new Set(xs.map(f).filter(Boolean)).size;

// Sample rows, used only while a company has no lots, so the page can be seen. Shown with a "Sample data" label.
// The same people and places as the click-through demo.
// The demo's four quality checks, rated Good, Fair or Poor in a fixed pattern, scored 100, 50 or 0.
const demoScore = (j: number) => Math.round([0, 1, 2, 3].reduce((a, n) => { const r = (j * 7 + n * 3) % 10; return a + (r < 6 ? 100 : r < 9 ? 50 : 0); }, 0) / 4);
// Sample villages, at their town centres (approximate).
const PLACE: Record<string, [number, number]> = { Avinashi: [77.27, 11.19], Hosur: [77.83, 12.74], Jalna: [75.89, 19.84], Nashik: [73.79, 20.0], Haveri: [75.4, 14.79], Kolar: [78.13, 13.14], Kurnool: [78.04, 15.83], Guntur: [80.44, 16.31] };
export function sampleLots(): TreeLot[] {
  const officers = [['o1', 'Ravi Kumar', 'Tamil Nadu', 2], ['o2', 'Meena Patil', 'Maharashtra', 1], ['o3', 'Suresh Gowda', 'Karnataka', 72], ['o4', 'Lakshmi Reddy', 'Andhra Pradesh', 5]] as const;
  const orgs = [['g1', 'o1', 'S. Murugan', 'Avinashi'], ['g2', 'o1', 'K. Selvi', 'Hosur'], ['g3', 'o2', 'V. Jadhav', 'Jalna'], ['g4', 'o2', 'A. Shinde', 'Nashik'], ['g5', 'o3', 'B. Naik', 'Haveri'], ['g6', 'o3', 'M. Hegde', 'Kolar'], ['g7', 'o4', 'P. Naidu', 'Kurnool'], ['g8', 'o4', 'S. Rao', 'Guntur']] as const;
  const names = ['R. Selvam', 'N. Manjunath', 'T. Arumugam', 'D. Pawar', 'S. Kale', 'G. More', 'H. Patil', 'C. Gowda', 'Y. Shetty', 'L. Basavaraj', 'J. Reddy', 'K. Rao', 'M. Babu', 'V. Prasad', 'E. Raju', 'A. Devi', 'P. Kannan', 'B. Lokesh', 'U. Deshmukh', 'O. Yadav'];
  const crops = ['tomato', 'chilli', 'okra', 'watermelon', 'cucumber'], stages = ['nursery', 'vegetative', 'crossing', 'preharvest', 'harvest', 'past harvest'];
  const out: TreeLot[] = [];
  names.forEach((n, i) => {
    const g = orgs[i % 8], o = officers.find((x) => x[0] === g[1])!;
    for (let k = 0; k < (i % 3 === 0 ? 2 : 1); k++) {
      const st = (i * 5 + k * 2 + 1) % 6, crop = crops[(i + k) % 5], area = 0.5 + (i % 4) * 0.5, target = area * 40, visits = st < 5 ? 1 + (i % 2) : 0;
      out.push({
        id: `l${out.length}`, lot_code: `${crop.slice(0, 1).toUpperCase()}26-${String(out.length + 1).padStart(4, '0')}`, crop, hybrid: `${crop.slice(0, 2).toUpperCase()}-${101 + i}`, plot: `Plot ${k + 1}`, state: o[2],
        officer_id: o[0], officer: o[1], organiser_id: g[0], organiser: g[2], organiser_village: g[3], grower_id: `f${i}`, grower: n, village: g[3],
        area, area_unit: 'acre', stage: stages[st], day_no: 10 + st * 18, days_late: st < 5 && i % 5 === 0 ? (i % 3) + 2 : 0,
        days_to_harvest: st < 4 ? (4 - st) * 18 - (i % 10) : st === 4 ? -3 : -20, progress_pct: Math.min(100, st * 20), last_visit: null, next_due: null,
        target_kg: target, received_kg: st === 5 ? target * (0.7 + (i % 4) * 0.1) : st === 4 ? target * 0.3 : 0,
        quality: st >= 4 ? demoScore(out.length) : null, pickings: st >= 4 ? 2 + (i % 3) : 0, visits_7d: visits, on_site_7d: visits,
        pin_lng: PLACE[g[3]][0] + 0.45 * Math.cos(out.length * 2.4), pin_lat: PLACE[g[3]][1] + 0.45 * Math.sin(out.length * 2.4),
        open_flags: 0, open_asks: out.length === 4 || out.length === 12 ? 1 : 0, last_sync: new Date(Date.now() - o[3] * 3600000).toISOString(),
      });
    }
  });
  return out;
}
