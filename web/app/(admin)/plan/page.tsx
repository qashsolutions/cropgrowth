'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { fmt } from '@/components/Bars';
import { supabase } from '@/lib/supabase';
import { useAccess } from '@/lib/access-context';
import { CROP_LABEL } from '@/lib/defaults';

type Hybrid = { id: string; name: string; crop: string };
type Target = { id: string; season: string; year: number; hybrid_id: string; target_area: number | null; target_seed_kg: number | null };
type Stock = { id: string; hybrid: string; crop: string; kind: string; lot_number: string; quantity_g: number | null; issued_g: number; balance_g: number | null; lots: number };

const SEASONS = ['Kharif', 'Rabi'];
const num = (s: string) => (s.trim() === '' ? null : Number(s));

// Production targets (fields TG01, TG02) and parent seed stock (PL01, rule R15). Owners and admins change them.
export default function Plan() {
  const access = useAccess();
  const canEdit = ['owner', 'admin'].includes(access?.role ?? '');
  const [companyId, setCompanyId] = useState<string | null>(null);
  const [unit, setUnit] = useState('acre');
  const [hybrids, setHybrids] = useState<Hybrid[]>([]);
  const [targets, setTargets] = useState<Target[]>([]);
  const [stock, setStock] = useState<Stock[]>([]);
  const [form, setForm] = useState({ season: 'Kharif', year: String(new Date().getFullYear()), hybrid: '', area: '', kg: '' });
  const [qty, setQty] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [note, setNote] = useState<string | null>(null);

  const load = useCallback(async () => {
    const db = supabase();
    const [c, h, t, s] = await Promise.all([
      db.from('companies').select('id,area_unit').maybeSingle(),
      db.from('hybrids').select('id,name,crop').order('name'),
      db.from('production_targets').select('id,season,year,hybrid_id,target_area,target_seed_kg').order('year', { ascending: false }).order('season'),
      db.rpc('seed_balance'),
    ]);
    const problem = c.error ?? h.error ?? t.error ?? s.error;
    if (problem) { setError(problem.message); return; }
    setCompanyId(c.data?.id ?? null); setUnit(c.data?.area_unit ?? 'acre');
    setHybrids(h.data ?? []); setTargets((t.data as Target[]) ?? []); setStock((s.data as Stock[]) ?? []);
    setForm((f) => ({ ...f, hybrid: f.hybrid || h.data?.[0]?.id || '' }));
  }, []);
  useEffect(() => { load(); }, [load]);

  async function run(action: () => PromiseLike<{ error: { message: string } | null }>, done: string) {
    setBusy(true); setError(null); setNote(null);
    const { error: e } = await action();
    setBusy(false);
    if (e) setError(e.message.includes('check constraint') ? 'Check the numbers. They must be above zero.' : e.message); else setNote(done);
    await load();
  }

  const db = supabase();
  const hybrid = (id: string) => hybrids.find((h) => h.id === id);

  return (
    <>
      <h1>Plan</h1>
      <span className="hint">Set targets and parent seed stock here.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {note && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />{note}</span>}

      <h2><Icon name="target" size={16} />Production targets</h2>
      {canEdit && (
        <form className="card row" onSubmit={(e) => {
          e.preventDefault();
          const year = Number(form.year), area = num(form.area), kg = num(form.kg);
          if (!companyId || !form.hybrid) return;
          if (!Number.isInteger(year) || year < 2020 || year > 2100) { setError('Enter a year from 2020 to 2100.'); return; }
          if (area === null && kg === null) { setError('Enter a target area or seed weight.'); return; }
          if ([area, kg].some((v) => v !== null && !(Number.isFinite(v) && v > 0))) { setError('Check the numbers. They must be above zero.'); return; }
          run(() => db.from('production_targets').upsert(
            { company_id: companyId, season: form.season, year, hybrid_id: form.hybrid, target_area: area, target_seed_kg: kg },
            { onConflict: 'company_id,season,year,hybrid_id' }), 'Target saved.').then(() => setForm((f) => ({ ...f, area: '', kg: '' })));
        }}>
          <label style={{ flex: '1 1 120px' }}>Season
            <select value={form.season} onChange={(e) => setForm({ ...form, season: e.target.value })}>{SEASONS.map((s) => <option key={s}>{s}</option>)}</select>
          </label>
          <label style={{ flex: '1 1 100px' }}>Year
            <input required inputMode="numeric" maxLength={4} value={form.year} onChange={(e) => setForm({ ...form, year: e.target.value })} />
          </label>
          <label style={{ flex: '2 1 200px' }}>Hybrid
            <select required value={form.hybrid} onChange={(e) => setForm({ ...form, hybrid: e.target.value })}>
              {hybrids.map((h) => <option key={h.id} value={h.id}>{h.name} ({CROP_LABEL[h.crop] ?? h.crop})</option>)}
            </select>
          </label>
          <label style={{ flex: '1 1 130px' }}>Target area ({unit}s)
            <input inputMode="decimal" value={form.area} onChange={(e) => setForm({ ...form, area: e.target.value })} />
          </label>
          <label style={{ flex: '1 1 130px' }}>Target seed (kg)
            <input inputMode="decimal" value={form.kg} onChange={(e) => setForm({ ...form, kg: e.target.value })} />
          </label>
          <button className="btn" disabled={busy || hybrids.length === 0}><Icon name="check" />Save target</button>
          {hybrids.length === 0 && <span className="hint" style={{ flexBasis: '100%' }}>Add a hybrid first.</span>}
        </form>
      )}
      <span className="hint">Saving the same season and hybrid replaces it.</span>
      <div className="tablebox">
        <table>
          <thead><tr><th>Season</th><th>Hybrid</th><th>Crop</th><th>Target area ({unit}s)</th><th>Target seed (kg)</th>{canEdit && <th></th>}</tr></thead>
          <tbody>
            {targets.map((t) => (
              <tr key={t.id}>
                <td>{t.season} {t.year}</td><td>{hybrid(t.hybrid_id)?.name ?? ''}</td><td>{CROP_LABEL[hybrid(t.hybrid_id)?.crop ?? ''] ?? ''}</td>
                <td>{fmt(t.target_area)}</td><td>{fmt(t.target_seed_kg)}</td>
                {canEdit && <td><button className="btn ghost" disabled={busy} onClick={() => run(() => db.from('production_targets').delete().eq('id', t.id), 'Target removed.')}><Icon name="x" />Remove</button></td>}
              </tr>
            ))}
            {targets.length === 0 && <tr><td colSpan={canEdit ? 6 : 5} className="hint">No targets yet.</td></tr>}
          </tbody>
        </table>
      </div>

      <h2><Icon name="scale" size={16} />Parent seed stock</h2>
      <span className="hint">Enter stock in grams. Issued seed comes from lots.</span>
      <div className="tablebox">
        <table>
          <thead><tr><th>Hybrid</th><th>Parent</th><th>Lot number</th><th>Stock (g)</th><th>Issued (g)</th><th>Lots</th><th>Left (g)</th></tr></thead>
          <tbody>
            {stock.map((s) => {
              const value = qty[s.id] ?? (s.quantity_g === null ? '' : String(s.quantity_g));
              return (
                <tr key={s.id}>
                  <td>{s.hybrid}</td><td>{s.kind === 'female' ? 'Female' : 'Male'}</td><td>{s.lot_number}</td>
                  <td>
                    {canEdit ? (
                      <span style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
                        <input aria-label={`Stock in grams for ${s.lot_number}`} inputMode="decimal" style={{ width: 110 }} value={value} onChange={(e) => setQty({ ...qty, [s.id]: e.target.value })} />
                        {qty[s.id] !== undefined && qty[s.id] !== (s.quantity_g === null ? '' : String(s.quantity_g)) && (
                          <button className="btn ghost" disabled={busy} onClick={() => {
                            const v = num(qty[s.id]);
                            if (v !== null && !(Number.isFinite(v) && v >= 0)) { setError('Stock must be zero or more.'); return; }
                            run(() => db.from('parent_lots').update({ quantity_g: v }).eq('id', s.id), 'Stock saved.').then(() => setQty(({ [s.id]: _, ...rest }) => rest));
                          }}><Icon name="check" />Save</button>
                        )}
                      </span>
                    ) : fmt(s.quantity_g)}
                  </td>
                  <td>{fmt(s.issued_g)}</td><td>{s.lots}</td>
                  <td>
                    {s.balance_g === null ? <span className="hint">Enter stock</span>
                      : s.balance_g < 0 ? <span className="tag" style={{ color: 'var(--warn)' }}><Icon name="alert" size={16} />Short by {fmt(-s.balance_g)}</span>
                      : <span className="tag"><Icon name="check" size={16} />{fmt(s.balance_g)}</span>}
                  </td>
                </tr>
              );
            })}
            {stock.length === 0 && <tr><td colSpan={7} className="hint">No parent lots yet. Add them under Hybrids.</td></tr>}
          </tbody>
        </table>
      </div>
    </>
  );
}
