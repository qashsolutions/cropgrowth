'use client';
import { useEffect, useState } from 'react';
import { Icon } from './Icon';
import { cropName, type TreeLot } from '@/lib/tree';

// A map of India with one pin per lot, at the plot's saved GPS point.
// Borders: DataMeet India maps (CC BY 4.0), simplified, in public/maps/india.json.
// The map zooms to the pins it is given. Green with a tick: all fine. Red with "!": needs a look.
type India = { w: number; h: number; outline: string; states: Record<string, string> };
let cache: Promise<India | null> | null = null;
const load = () => (cache ??= fetch('/maps/india.json').then((r) => (r.ok ? r.json() : null)).catch(() => null));

const C = Math.cos((22.5 * Math.PI) / 180);
const proj = (lon: number, lat: number): [number, number] => [(lon - 68) * C * 20, (37.2 - lat) * 20];
const f1 = (n: number) => Math.round(n * 10) / 10;
const ASPECT = 1.9; // wide and low, so the cards below stay in view
const GREEN = '#1F6B3A', RED = '#B3261E';
export const needsLook = (l: TreeLot) => l.days_late > 0 || l.open_asks > 0 || l.open_flags > 0 || l.visits_7d > l.on_site_7d;

export function IndiaMap({ lots, onOpen }: { lots: TreeLot[]; onOpen: (l: TreeLot) => void }) {
  const [india, setIndia] = useState<India | null | undefined>(undefined);
  useEffect(() => { load().then(setIndia); }, []);

  const pinned = lots.filter((l) => l.pin_lat != null && l.pin_lng != null);
  const missing = lots.length - pinned.length;
  if (india === undefined) return <div className="hm-map card"><span className="hint">Loading the map</span></div>;
  if (india === null) return null;

  // Zoom to the pins, with room around them. A single lot still shows its district and neighbours.
  let x0 = 0, y0 = 0, W = india.w, H = india.h; // no pins: all of India
  const pts = pinned.map((l) => proj(Number(l.pin_lng), Number(l.pin_lat)));
  if (pts.length) {
    const xs = pts.map((p) => p[0]), ys = pts.map((p) => p[1]);
    const cx = (Math.min(...xs) + Math.max(...xs)) / 2, cy = (Math.min(...ys) + Math.max(...ys)) / 2;
    W = Math.max(Math.max(...xs) - Math.min(...xs) + 90, 120); H = Math.max(Math.max(...ys) - Math.min(...ys) + 85, 80);
    if (W / H < ASPECT) W = H * ASPECT; else H = W / ASPECT;
    if (W > india.w) { W = india.w; H = W / ASPECT; }
    x0 = cx - W / 2; y0 = cy - H / 2 - 6;
  }
  const u = W / 780, zoomed = W < india.w * 0.95;
  const worked = new Set(lots.map((l) => (l.state || '').toLowerCase()));
  const pins = pinned.map((l, i) => {
    const [x, y] = pts[i], r = 9 * u, cy = y - 22 * u, red = needsLook(l);
    const drop = `M${f1(x)} ${f1(y)}C${f1(x - 2 * u)} ${f1(y - 7 * u)} ${f1(x - r)} ${f1(cy + 6 * u)} ${f1(x - r)} ${f1(cy)}A${f1(r)} ${f1(r)} 0 1 1 ${f1(x + r)} ${f1(cy)}C${f1(x + r)} ${f1(cy + 6 * u)} ${f1(x + 2 * u)} ${f1(y - 7 * u)} ${f1(x)} ${f1(y)}Z`;
    const mark = red ? `M${f1(x)} ${f1(cy - 4.5 * u)}V${f1(cy + 1 * u)}M${f1(x)} ${f1(cy + 4 * u)}V${f1(cy + 4.5 * u)}`
      : `M${f1(x - 4 * u)} ${f1(cy)}L${f1(x - 1 * u)} ${f1(cy + 3 * u)}L${f1(x + 4.5 * u)} ${f1(cy - 3.5 * u)}`;
    return { l, x, y, red, drop, mark };
  }).sort((a, b) => Number(a.red) - Number(b.red) || a.y - b.y);
  const red = pins.filter((p) => p.red).length;

  return (
    <div className="hm-map card">
      <div className="hm-map-head">
        <h2><Icon name="pin" />{lots.length === 1 ? 'Where this lot is' : 'Where the lots are'}</h2>
        {lots.length > 1 && <span className="hm-map-key">
          <span className="hm-chip green"><Icon name="check" size={14} />All fine {pins.length - red}</span>
          <span className="hm-chip red"><Icon name="alert" size={14} />Needs a look {red}</span>
        </span>}
      </div>
      <div className="hm-map-box">
        <svg viewBox={`${f1(x0)} ${f1(y0)} ${f1(W)} ${f1(H)}`} role="img" aria-label={`Map of India with ${pins.length} lots`}>
          {Object.entries(india.states).map(([n, d]) => <path key={n} d={d} fill={worked.has(n.toLowerCase()) ? '#D3E5D0' : '#E9EDE5'} stroke="#fff" strokeWidth={f1(1.2 * u)} />)}
          <path d={india.outline} fill="none" stroke="#8FA58A" strokeWidth={f1(1.6 * u)} />
          {pins.map((p) => (
            <g key={p.l.id} className="hm-pin" role="button" tabIndex={0} aria-label={`${p.l.grower}, ${cropName(p.l.crop)}${p.red ? ', needs a look' : ''}. Open the lot.`}
              onClick={() => onOpen(p.l)} onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onOpen(p.l); } }}>
              <title>{`${p.l.grower} · ${cropName(p.l.crop)} · ${p.l.lot_code}\n${p.l.village} · ${p.l.officer}${p.red ? '\nNeeds a look' : ''}`}</title>
              <ellipse cx={f1(p.x)} cy={f1(p.y)} rx={f1(5 * u)} ry={f1(2 * u)} fill="#14201A" fillOpacity={0.22} />
              <path d={p.drop} fill={p.red ? RED : GREEN} stroke="#fff" strokeWidth={f1(1.8 * u)} />
              <path d={p.mark} fill="none" stroke="#fff" strokeWidth={f1(2 * u)} strokeLinecap="round" strokeLinejoin="round" />
            </g>
          ))}
        </svg>
        {zoomed && (
          <svg className="hm-map-inset" viewBox={`0 0 ${india.w} ${india.h}`} aria-hidden="true">
            <path d={india.outline} fill="#E3EADF" stroke="#8FA58A" strokeWidth={3} />
            <rect x={f1(x0)} y={f1(y0)} width={f1(W)} height={f1(H)} fill="#1F6B3A" fillOpacity={0.12} stroke="#1F6B3A" strokeWidth={5} />
          </svg>
        )}
        {!pins.length && <span className="hm-map-empty hint"><Icon name="pin" size={16} />No plot pins yet. Officers set them on the phone.</span>}
      </div>
      <span className="hint">
        {missing > 0 ? `${missing} ${missing === 1 ? 'lot has' : 'lots have'} no plot pin. ` : ''}{lots.length > 1 ? 'Click a pin to open the lot. ' : ''}Map: DataMeet India, CC BY 4.0.
      </span>
    </div>
  );
}
