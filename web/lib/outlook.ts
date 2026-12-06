// The Overview page's grouping, sorting and searching. No rule is worked out here: day number, stage,
// days to harvest and progress all come from the server (company_outlook). This file only groups, adds up and orders.
export type OutLot = {
  id: string; lot_code: string; state: string; district: string; village: string; officers: string; organiser: string; grower: string; plot: string;
  crop: string; hybrid: string; season: string; year: number; status: string; stage: string; day_no: number | null; days_late: number;
  area: number | null; area_unit: string; walked_area: number | null; harvest_from: string | null; harvest_to: string | null;
  days_to_harvest: number | null; progress_pct: number | null; projected_kg: number | null;
};
export type Level = 'officers' | 'state' | 'crop' | 'organiser' | 'grower';
export type SortBy = 'area' | 'name' | 'day' | 'harvest';
export type OutRow = {
  key: string; depth: number; isGroup: boolean; level: string; label: string; sub: string; lots: number; growers: number; area: number; share: number;
  stage: string; day: string; harvest: string; soon: boolean; progress: number | null; open: boolean;
};

export const LEVEL_LABEL: Record<Level, string> = { officers: 'Field officer', state: 'State', crop: 'Crop', organiser: 'Organiser', grower: 'Grower' };
export const STAGE_LABEL: Record<string, string> = {
  registration: 'Not planted', nursery: 'Nursery', sowing: 'Sowing', vegetative: 'Vegetative', crossing: 'Crossing', preharvest: 'Pre-harvest', harvest: 'Harvest',
  'past harvest': 'Past harvest', closed: 'Closed',
};
export const stageLabel = (s: string) => STAGE_LABEL[s] ?? s;

// Group by one thing first, then always officer, organiser and grower beneath it.
export const levelsFor = (first: Level): Level[] => [first, ...(['officers', 'organiser', 'grower'] as Level[]).filter((l) => l !== first)];

// Every word typed must appear somewhere in the lot's text. Case does not matter.
export function matches(query: string, texts: (string | number | null | undefined)[]): boolean {
  const words = query.trim().toLowerCase().split(/\s+/).filter(Boolean);
  if (!words.length) return true;
  const hay = texts.filter((t) => t !== null && t !== undefined).join(' ').toLowerCase();
  return words.every((w) => hay.includes(w));
}

export function harvestText(d: number | null): string {
  if (d === null) return 'Not planted';
  if (d > 1) return `In ${d} days`;
  if (d === 1) return 'In 1 day';
  if (d === 0) return 'Starts today';
  return d === -1 ? 'Started 1 day ago' : `Started ${-d} days ago`;
}

const sum = (xs: (number | null)[]) => xs.reduce<number>((a, b) => a + (Number(b) || 0), 0);
const round2 = (n: number) => Math.round(n * 100) / 100;

const HARVESTING = 99998, UNPLANTED = 99999;
type Node = { key: string; name: string; lots: OutLot[]; area: number; dayMax: number; harvestMin: number };
function order(a: Node, b: Node, by: SortBy): number {
  if (by === 'name') return a.name.localeCompare(b.name);
  if (by === 'day') return b.dayMax - a.dayMax || a.name.localeCompare(b.name);
  if (by === 'harvest') return a.harvestMin - b.harvestMin || a.name.localeCompare(b.name);
  return b.area - a.area || a.name.localeCompare(b.name);
}
function node(key: string, name: string, lots: OutLot[]): Node {
  const days = lots.map((l) => l.day_no).filter((d): d is number => d !== null), harvest = lots.map((l) => l.days_to_harvest).filter((d): d is number => d !== null);
  // Nearest harvest still to come. Groups that are only harvesting sort after those, and unplanted ones last.
  const ahead = harvest.filter((d) => d >= 0);
  return { key, name, lots, area: sum(lots.map((l) => l.area)), dayMax: days.length ? Math.max(...days) : -1, harvestMin: ahead.length ? Math.min(...ahead) : harvest.length ? HARVESTING : UNPLANTED };
}

export function groupTotals(lots: OutLot[], level: Level, cropLabel: (c: string) => string): { label: string; area: number; lots: number }[] {
  const map = new Map<string, OutLot[]>();
  for (const l of lots) { const k = level === 'crop' ? cropLabel(l.crop) : String(l[level]); map.set(k, [...(map.get(k) ?? []), l]); }
  return [...map.entries()].map(([label, ls]) => ({ label, area: round2(sum(ls.map((l) => l.area))), lots: ls.length })).sort((a, b) => b.area - a.area);
}

export function buildRows(all: OutLot[], o: { first: Level; sortBy: SortBy; query: string; open: Set<string>; cropLabel: (c: string) => string }): { rows: OutRow[]; shown: OutLot[] } {
  const shown = all.filter((l) => matches(o.query, [l.lot_code, l.state, l.district, l.village, l.officers, l.organiser, l.grower, l.plot, o.cropLabel(l.crop), l.hybrid, stageLabel(l.stage), l.season, l.year]));
  const levels = levelsFor(o.first), rows: OutRow[] = [], searching = o.query.trim() !== '';
  const walk = (lots: OutLot[], depth: number, prefix: string) => {
    if (depth === levels.length) {
      for (const n of lots.map((l) => node(`${prefix}\u001f${l.id}`, l.lot_code, [l])).sort((a, b) => order(a, b, o.sortBy))) {
        const l = n.lots[0];
        rows.push({ key: n.key, depth, isGroup: false, level: 'Lot', label: l.lot_code, sub: `${o.cropLabel(l.crop)} · ${l.hybrid} · ${l.plot}`, lots: 1, growers: 1, area: round2(Number(l.area) || 0), share: 0,
          stage: stageLabel(l.stage), day: l.day_no === null ? 'Not planted' : `Day ${l.day_no}`, harvest: harvestText(l.days_to_harvest), soon: l.days_to_harvest !== null && l.days_to_harvest >= 0 && l.days_to_harvest <= 14, progress: l.progress_pct, open: false });
      }
      return;
    }
    const level = levels[depth], map = new Map<string, OutLot[]>();
    for (const l of lots) { const k = level === 'crop' ? o.cropLabel(l.crop) : String(l[level]); map.set(k, [...(map.get(k) ?? []), l]); }
    const nodes = [...map.entries()].map(([name, ls]) => node(`${prefix}\u001f${name}`, name, ls)).sort((a, b) => order(a, b, o.sortBy));
    const most = Math.max(...nodes.map((n) => n.area), 0);
    for (const n of nodes) {
      const open = searching || o.open.has(n.key);
      const stages = new Map<string, number>();
      for (const l of n.lots) stages.set(stageLabel(l.stage), (stages.get(stageLabel(l.stage)) ?? 0) + 1);
      const days = n.lots.map((l) => l.day_no).filter((d): d is number => d !== null), first = n.lots[0];
      rows.push({ key: n.key, depth, isGroup: true, level: LEVEL_LABEL[level], label: n.name, sub: level === 'grower' ? `${first.village}, ${first.district}` : level === 'state' ? '' : level === 'crop' ? '' : '',
        lots: n.lots.length, growers: new Set(n.lots.map((l) => `${l.grower}|${l.village}`)).size, area: round2(n.area), share: most > 0 ? Math.round(n.area * 100 / most) : 0,
        stage: [...stages.entries()].sort((a, b) => b[1] - a[1]).slice(0, 2).map(([s, c]) => `${c} ${s}`).join(', '),
        day: !days.length ? 'Not planted' : Math.min(...days) === Math.max(...days) ? `Day ${days[0]}` : `Day ${Math.min(...days)} to ${Math.max(...days)}`,
        harvest: n.harvestMin === UNPLANTED ? 'Not planted' : n.harvestMin === HARVESTING ? 'Harvesting' : `Next ${harvestText(n.harvestMin).toLowerCase()}`, soon: n.harvestMin <= 14, progress: null, open });
      if (open) walk(n.lots, depth + 1, n.key);
    }
  };
  walk(shown, 0, '');
  return { rows, shown };
}

export function allGroupKeys(all: OutLot[], first: Level, cropLabel: (c: string) => string): string[] {
  const levels = levelsFor(first), keys: string[] = [];
  const walk = (lots: OutLot[], depth: number, prefix: string) => {
    if (depth === levels.length) return;
    const level = levels[depth], map = new Map<string, OutLot[]>();
    for (const l of lots) { const k = level === 'crop' ? cropLabel(l.crop) : String(l[level]); map.set(k, [...(map.get(k) ?? []), l]); }
    for (const [name, ls] of map) { keys.push(`${prefix}\u001f${name}`); walk(ls, depth + 1, `${prefix}\u001f${name}`); }
  };
  walk(all, 0, '');
  return keys;
}
