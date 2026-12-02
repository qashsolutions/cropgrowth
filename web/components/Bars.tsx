'use client';
import { useState } from 'react';

// One bar chart for the whole site. Rules it follows (see docs/decisions.md):
// fixed colour order, never cycled; one axis; thin bars with a gap; a legend when there are two or more series;
// a hover box for every bar; and the same numbers as a table underneath.
export const SERIES_COLOURS = ['#1F6B3A', '#257de0', '#c9760a'];

export type Group = { label: string; values: (number | null)[] };

const nice = (max: number) => {
  if (max <= 0) return 1;
  const p = 10 ** Math.floor(Math.log10(max));
  return [1, 2, 2.5, 5, 10].map((m) => m * p).find((v) => v >= max) ?? 10 * p;
};
export const fmt = (n: number | null | undefined) => n === null || n === undefined || !Number.isFinite(n) ? '' : n.toLocaleString('en-IN', { maximumFractionDigits: 1 });

export function Bars({ title, groups, series, unit, max = 10 }: { title: string; groups: Group[]; series: string[]; unit: string; max?: number }) {
  const [tip, setTip] = useState<{ x: number; y: number; text: string } | null>(null);
  const shown = groups.slice(0, max);
  const top = nice(Math.max(0, ...shown.flatMap((g) => g.values.map((v) => v ?? 0))));
  const W = 720, H = 240, L = 52, R = 8, T = 10, B = 34;
  const slot = (W - L - R) / Math.max(shown.length, 1);
  const bar = Math.min(18, (slot - 12) / series.length - 2);
  const y = (v: number) => T + (H - T - B) * (1 - v / top);
  const empty = shown.every((g) => g.values.every((v) => !v));

  return (
    <figure className="card chart">
      <figcaption>{title}</figcaption>
      {series.length > 1 && (
        <div className="legend">{series.map((s, i) => <span key={s}><i style={{ background: SERIES_COLOURS[i] }} />{s}</span>)}</div>
      )}
      {empty ? <span className="hint">Nothing to show yet.</span> : (
        <div style={{ position: 'relative' }} onMouseLeave={() => setTip(null)}>
          <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label={`${title}. The table below has the same numbers.`} style={{ width: '100%', height: 'auto', display: 'block' }}>
            {[0, 0.25, 0.5, 0.75, 1].map((f) => (
              <g key={f}>
                <line x1={L} x2={W - R} y1={y(top * f)} y2={y(top * f)} stroke={f === 0 ? '#8E998B' : '#E6EAE3'} strokeWidth="1" />
                <text x={L - 8} y={y(top * f) + 4} textAnchor="end" fontSize="11" fill="#3F4A41">{fmt(top * f)}</text>
              </g>
            ))}
            {shown.map((g, gi) => {
              const x0 = L + slot * gi + (slot - (bar + 2) * series.length + 2) / 2;
              return (
                <g key={g.label + gi}>
                  {g.values.map((v, si) => {
                    if (!v || v <= 0) return null;
                    const x = x0 + (bar + 2) * si, h = Math.max(y(0) - y(v), 1), r = Math.min(4, bar / 2, h);
                    const text = `${g.label} · ${series[si]}: ${fmt(v)} ${unit}`;
                    return (
                      <g key={si} onMouseMove={(e) => { const box = e.currentTarget.ownerSVGElement!.getBoundingClientRect(); setTip({ x: e.clientX - box.left, y: e.clientY - box.top, text }); }}>
                        <rect x={x - 3} y={T} width={bar + 6} height={H - T - B} fill="transparent" />
                        <path d={`M${x},${y(0)} V${y(v) + r} Q${x},${y(v)} ${x + r},${y(v)} H${x + bar - r} Q${x + bar},${y(v)} ${x + bar},${y(v) + r} V${y(0)} Z`} fill={SERIES_COLOURS[si]}><title>{text}</title></path>
                      </g>
                    );
                  })}
                  <text x={L + slot * gi + slot / 2} y={H - B + 16} textAnchor="middle" fontSize="11" fill="#14201A">{g.label.length > 13 && shown.length > 4 ? `${g.label.slice(0, 12)}…` : g.label}<title>{g.label}</title></text>
                </g>
              );
            })}
            <text x={L} y={H - 4} fontSize="11" fill="#3F4A41">{unit}</text>
          </svg>
          {tip && <div className="tip" style={{ left: Math.min(tip.x + 12, 480), top: Math.max(tip.y - 34, 0) }}>{tip.text}</div>}
        </div>
      )}
      {groups.length > max && <span className="hint">Top {max} shown. The table has all {groups.length}.</span>}
      {!empty && (
        <details>
          <summary>Show as table</summary>
          <div style={{ overflowX: 'auto' }}>
            <table>
              <thead><tr><th></th>{series.map((s) => <th key={s}>{s} ({unit})</th>)}</tr></thead>
              <tbody>{groups.map((g, i) => <tr key={g.label + i}><td>{g.label}</td>{g.values.map((v, j) => <td key={j}>{fmt(v)}</td>)}</tr>)}</tbody>
            </table>
          </div>
        </details>
      )}
    </figure>
  );
}
