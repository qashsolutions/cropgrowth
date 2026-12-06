'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { useAccess } from '@/lib/access-context';

type Check = { id: string; key: string | null; label: string; hint: string | null; sort: number; weight: number; active: boolean };
const MAX_CUSTOM = 2;

// The company's own quality checks for a picking (rule R18): which ones the officer is asked,
// in what order, and how much each counts. Drag a row, or use the arrows. The score itself is
// worked out by the phone and the server, never here.
export default function Quality() {
  const access = useAccess();
  const canEdit = ['owner', 'admin'].includes(access?.role ?? '');
  const [companyId, setCompanyId] = useState<string | null>(null);
  const [list, setList] = useState<Check[]>([]);
  const [dirty, setDirty] = useState(false);
  const [dragging, setDragging] = useState<number | null>(null);
  const [over, setOver] = useState<number | null>(null);
  const [form, setForm] = useState({ label: '', hint: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [note, setNote] = useState<string | null>(null);

  const load = useCallback(async () => {
    const db = supabase();
    const [c, q] = await Promise.all([db.from('companies').select('id').maybeSingle(), db.from('quality_checks').select('id,key,label,hint,sort,weight,active').order('sort')]);
    if (c.error ?? q.error) { setError((c.error ?? q.error)!.message); return; }
    setCompanyId(c.data?.id ?? null); setList((q.data as Check[]) ?? []); setDirty(false);
  }, []);
  useEffect(() => { load(); }, [load]);

  const change = (i: number, patch: Partial<Check>) => { setList((l) => l.map((c, n) => (n === i ? { ...c, ...patch } : c))); setDirty(true); setNote(null); };
  const move = (from: number, to: number) => {
    if (to < 0 || to >= list.length || from === to) return;
    setList((l) => { const n = [...l]; const [x] = n.splice(from, 1); n.splice(to, 0, x); return n; });
    setDirty(true); setNote(null);
  };
  const total = list.filter((c) => c.active).reduce((a, c) => a + c.weight, 0);
  const custom = list.filter((c) => c.key === null).length;

  async function save() {
    if (list.some((c) => !Number.isInteger(c.weight) || c.weight < 0 || c.weight > 100)) { setError('Each weight must be 0 to 100.'); return; }
    if (list.some((c) => c.label.trim().length < 2 || c.label.trim().length > 40)) { setError('Each name needs 2 to 40 letters.'); return; }
    if (list.some((c) => c.active) && total === 0) { setError('Give one check a weight above zero.'); return; }
    setBusy(true); setError(null);
    const db = supabase();
    for (const [i, c] of list.entries()) {
      const { error: e } = await db.from('quality_checks').update({ sort: i + 1, weight: c.weight, active: c.active, label: c.label.trim(), hint: c.hint?.trim() || null }).eq('id', c.id);
      if (e) { setBusy(false); setError(e.message.includes('duplicate') ? 'Two checks have the same name.' : e.message); return; }
    }
    setBusy(false); setNote('Saved. Phones get it at their next sync.'); await load();
  }
  async function add(e: React.FormEvent) {
    e.preventDefault();
    if (!companyId) return;
    if (dirty) { setError('Save your changes first.'); return; }
    setBusy(true); setError(null);
    const { error: err } = await supabase().from('quality_checks').insert({ company_id: companyId, label: form.label.trim(), hint: form.hint.trim() || null, sort: list.length + 1, weight: 10 });
    setBusy(false);
    if (err) setError(err.message.includes('duplicate') ? 'A check has that name already.' : err.message); else { setForm({ label: '', hint: '' }); setNote('Check added.'); }
    await load();
  }

  return (
    <>
      <h1>Quality</h1>
      <span className="hint">What officers rate at each picking, and how much each counts.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {note && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />{note}</span>}

      <h2><Icon name="check" size={16} />Quality checks</h2>
      <span className="hint">{canEdit ? 'Drag a row to rank it. Or use the arrows.' : 'Only owners and admins can change these.'}</span>
      <div className="tablebox">
        <table className="quality">
          <thead><tr><th>Rank</th><th>Check</th><th>What the officer sees</th><th>Weight</th><th>Share of score</th><th>Asked</th></tr></thead>
          <tbody>
            {list.map((c, i) => {
              const share = c.active && total > 0 ? Math.round(c.weight * 100 / total) : 0;
              return (
                <tr key={c.id} draggable={canEdit} className={over === i && dragging !== null && dragging !== i ? 'over' : dragging === i ? 'drag' : ''}
                  onDragStart={(e) => { setDragging(i); e.dataTransfer.effectAllowed = 'move'; }} onDragEnd={() => { setDragging(null); setOver(null); }}
                  onDragOver={(e) => { if (dragging !== null) { e.preventDefault(); setOver(i); } }} onDrop={(e) => { e.preventDefault(); if (dragging !== null) move(dragging, i); setDragging(null); setOver(null); }}>
                  <td>
                    <span className="rank">
                      {canEdit && <span className="grip" aria-hidden="true"><Icon name="grip" size={18} /></span>}
                      <strong>{i + 1}</strong>
                      {canEdit && <>
                        <button className="mini" aria-label={`Move ${c.label} up`} disabled={i === 0} onClick={() => move(i, i - 1)}><Icon name="raise" size={16} /></button>
                        <button className="mini" aria-label={`Move ${c.label} down`} disabled={i === list.length - 1} onClick={() => move(i, i + 1)}><Icon name="open" size={16} /></button>
                      </>}
                    </span>
                  </td>
                  <td>
                    {canEdit ? <input aria-label={`Name of check ${i + 1}`} style={{ height: 40, minWidth: 180 }} maxLength={40} value={c.label} onChange={(e) => change(i, { label: e.target.value })} /> : c.label}
                    {c.key === null && <span className="mk-tag" style={{ marginLeft: 8 }}>Yours</span>}
                  </td>
                  <td>{canEdit ? <input aria-label={`Hint for ${c.label}`} style={{ height: 40, minWidth: 240 }} maxLength={120} value={c.hint ?? ''} onChange={(e) => change(i, { hint: e.target.value })} /> : c.hint}</td>
                  <td>{canEdit ? <input aria-label={`Weight of ${c.label}`} type="number" min={0} max={100} style={{ height: 40, width: 84 }} value={Number.isNaN(c.weight) ? '' : c.weight}
                    onChange={(e) => change(i, { weight: e.target.value === '' ? NaN : Math.round(Number(e.target.value)) })} /> : c.weight}</td>
                  <td><span className="sharecell">{c.active ? `${share}%` : 'Off'}<i aria-hidden="true"><b style={{ width: `${share}%` }} /></i></span></td>
                  <td>{canEdit
                    ? <button className="btn ghost" style={{ minHeight: 40 }} aria-pressed={c.active} onClick={() => change(i, { active: !c.active })}><Icon name={c.active ? 'check' : 'x'} size={16} />{c.active ? 'On' : 'Off'}</button>
                    : <span className="tag"><Icon name={c.active ? 'check' : 'x'} size={16} />{c.active ? 'On' : 'Off'}</span>}</td>
                </tr>
              );
            })}
            {list.length === 0 && <tr><td colSpan={6} className="hint">No checks yet.</td></tr>}
          </tbody>
        </table>
      </div>
      {canEdit && (
        <div className="row">
          <button className="btn" disabled={busy || !dirty} onClick={save}><Icon name="check" />Save order and weights</button>
          {dirty && <button className="btn ghost" disabled={busy} onClick={load}><Icon name="x" />Undo changes</button>}
        </div>
      )}
      <span className="hint">Good is 100 points, Fair 50, Poor 0. Each counts by its share.</span>
      <span className="hint">Past pickings keep the score they had.</span>

      {canEdit && (
        <>
          <h2><Icon name="plus" size={16} />Add your own check</h2>
          {custom >= MAX_CUSTOM ? <span className="hint">You have added {MAX_CUSTOM}. That is the limit.</span> : (
            <form className="card row" onSubmit={add}>
              <label style={{ flex: '1 1 220px' }}>Name
                <input required minLength={2} maxLength={40} value={form.label} onChange={(e) => setForm({ ...form, label: e.target.value })} />
              </label>
              <label style={{ flex: '2 1 300px' }}>What the officer sees
                <input maxLength={120} value={form.hint} onChange={(e) => setForm({ ...form, hint: e.target.value })} />
              </label>
              <button className="btn" disabled={busy}><Icon name="plus" />Add check</button>
            </form>
          )}
          <span className="hint">A company can add {MAX_CUSTOM} checks of its own.</span>
        </>
      )}
    </>
  );
}
