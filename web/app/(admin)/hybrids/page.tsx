'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { CROPS, CROP_LABEL } from '@/lib/defaults';

type Hybrid = { id: string; crop: string; name: string; method: string };
type Lot = { id: string; hybrid_id: string; kind: string; lot_number: string };

const METHODS: Record<string, string> = {
  hand: 'Hand crossing', male_sterile_genetic: 'Male sterile, genetic', male_sterile_cytoplasmic: 'Male sterile, cytoplasmic',
};

export default function Hybrids() {
  const [companyId, setCompanyId] = useState<string | null>(null);
  const [hybrids, setHybrids] = useState<Hybrid[]>([]);
  const [lots, setLots] = useState<Lot[]>([]);
  const [name, setName] = useState('');
  const [crop, setCrop] = useState('tomato');
  const [method, setMethod] = useState('hand');
  const [lotHybrid, setLotHybrid] = useState('');
  const [lotKind, setLotKind] = useState('female');
  const [lotNumber, setLotNumber] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    const db = supabase();
    const [c, h, l] = await Promise.all([
      db.from('companies').select('id').maybeSingle(),
      db.from('hybrids').select('id,crop,name,method').order('name'),
      db.from('parent_lots').select('id,hybrid_id,kind,lot_number').order('lot_number'),
    ]);
    const problem = c.error ?? h.error ?? l.error;
    if (problem) { setError(problem.message); return; }
    setCompanyId(c.data?.id ?? null); setHybrids(h.data ?? []); setLots(l.data ?? []);
    setLotHybrid((cur) => cur || h.data?.[0]?.id || '');
  }, []);

  useEffect(() => { load(); }, [load]);

  async function run(action: () => PromiseLike<{ error: { message: string } | null }>) {
    setBusy(true); setError(null);
    const { error: e } = await action();
    setBusy(false);
    if (e) setError(e.message.includes('duplicate') ? 'That name is already used.' : e.message);
    await load();
  }

  const db = supabase();
  const lotsOf = (id: string, kind: string) =>
    lots.filter((l) => l.hybrid_id === id && l.kind === kind).map((l) => l.lot_number).join(', ') || 'None';

  return (
    <>
      <h1>Hybrids</h1>
      {error && <span className="err"><Icon name="alert" />{error}</span>}

      <form className="card row" onSubmit={(e) => {
        e.preventDefault();
        if (!companyId) return;
        run(() => db.from('hybrids').insert({ company_id: companyId, name: name.trim(), crop, method })).then(() => setName(''));
      }}>
        <label style={{ flex: '2 1 200px' }}>Hybrid name
          <input required value={name} onChange={(e) => setName(e.target.value)} />
        </label>
        <label style={{ flex: '1 1 140px' }}>Crop
          <select value={crop} onChange={(e) => setCrop(e.target.value)}>
            {CROPS.map((c) => <option key={c} value={c}>{CROP_LABEL[c]}</option>)}
          </select>
        </label>
        <label style={{ flex: '1 1 220px' }}>Method
          <select value={method} onChange={(e) => setMethod(e.target.value)}>
            {Object.entries(METHODS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
        <button className="btn" disabled={busy}><Icon name="plus" />Add hybrid</button>
      </form>

      <div className="tablebox">
        <table>
          <thead><tr><th>Hybrid</th><th>Crop</th><th>Method</th><th>Female lots</th><th>Male lots</th></tr></thead>
          <tbody>
            {hybrids.map((h) => (
              <tr key={h.id}>
                <td>{h.name}</td><td>{CROP_LABEL[h.crop] ?? h.crop}</td><td>{METHODS[h.method] ?? h.method}</td>
                <td>{lotsOf(h.id, 'female')}</td><td>{lotsOf(h.id, 'male')}</td>
              </tr>
            ))}
            {hybrids.length === 0 && <tr><td colSpan={5} className="hint">No hybrids yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Officers pick from this list.</span>

      <h2><Icon name="leaf" size={16} />Parent seed lots</h2>
      <form className="card row" onSubmit={(e) => {
        e.preventDefault();
        if (!companyId || !lotHybrid) return;
        run(() => db.from('parent_lots').insert({ company_id: companyId, hybrid_id: lotHybrid, kind: lotKind, lot_number: lotNumber.trim() })).then(() => setLotNumber(''));
      }}>
        <label style={{ flex: '1 1 180px' }}>Hybrid
          <select value={lotHybrid} onChange={(e) => setLotHybrid(e.target.value)} required>
            {hybrids.map((h) => <option key={h.id} value={h.id}>{h.name}</option>)}
          </select>
        </label>
        <label style={{ flex: '1 1 140px' }}>Parent
          <select value={lotKind} onChange={(e) => setLotKind(e.target.value)}>
            <option value="female">Female</option><option value="male">Male</option>
          </select>
        </label>
        <label style={{ flex: '2 1 200px' }}>Lot number
          <input required value={lotNumber} onChange={(e) => setLotNumber(e.target.value)} />
        </label>
        <button className="btn" disabled={busy || hybrids.length === 0}><Icon name="plus" />Add lot</button>
        {hybrids.length === 0 && <span className="hint" style={{ flexBasis: '100%' }}>Add a hybrid first.</span>}
      </form>
    </>
  );
}
