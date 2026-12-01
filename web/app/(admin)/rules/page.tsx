'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { CROPS, CROP_LABEL, STAGES, STAGE_LABEL } from '@/lib/defaults';

type Rule = {
  id: string; crop: string | null; stage: string | null; field_id: string; comparison: string; value: string | null;
  action: string; action_arg: string | null; enabled: boolean; tested_at: string | null;
};

// Fields a rule can read. IDs match spec/fields.csv. "yesno" values are stored as true or false.
const FIELDS: Record<string, { label: string; kind: 'number' | 'choice' | 'yesno'; choices?: string[] }> = {
  X07: { label: 'Fruit set %', kind: 'number' },
  day: { label: 'Day number', kind: 'number' },
  V05: { label: 'Crop condition', kind: 'choice', choices: ['good', 'fair', 'poor'] },
  VG02: { label: 'Nearest same crop, m', kind: 'number' },
  VG04: { label: 'Off-types seen', kind: 'number' },
  X01: { label: 'Crossing started', kind: 'yesno' },
  X03: { label: 'Tags in use', kind: 'yesno' },
  V07: { label: 'Pest or disease seen', kind: 'yesno' },
};
const COMPARE: Record<string, string> = {
  below: 'is below', above: 'is above', is: 'is', is_not: 'is not', is_empty: 'is empty', same_2_visits: 'is, 2 visits running',
};
const ACTIONS: Record<string, string> = { flag_lot: 'Flag the lot', message: 'Show a message (phone app)' };
const show = (r: Rule) => {
  const f = FIELDS[r.field_id];
  const v = f?.kind === 'yesno' ? (r.value === 'true' ? 'Yes' : 'No') : r.value ?? '';
  return `${f?.label ?? r.field_id} ${COMPARE[r.comparison] ?? r.comparison} ${r.comparison === 'is_empty' ? '' : v}`.trim();
};

export default function Rules() {
  const [companyId, setCompanyId] = useState<string | null>(null);
  const [rules, setRules] = useState<Rule[]>([]);
  const [crop, setCrop] = useState('');
  const [stage, setStage] = useState('');
  const [field, setField] = useState('X07');
  const [comparison, setComparison] = useState('below');
  const [value, setValue] = useState('');
  const [action, setAction] = useState('flag_lot');
  const [message, setMessage] = useState('');
  const [samples, setSamples] = useState<Record<string, string>>({});
  const [results, setResults] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    const db = supabase();
    const [c, r] = await Promise.all([
      db.from('companies').select('id').maybeSingle(),
      db.from('rules').select('id,crop,stage,field_id,comparison,value,action,action_arg,enabled,tested_at').order('updated_at'),
    ]);
    const problem = c.error ?? r.error;
    if (problem) { setError(problem.message); return; }
    setCompanyId(c.data?.id ?? null); setRules((r.data as Rule[]) ?? []);
  }, []);

  useEffect(() => { load(); }, [load]);

  async function run(action: () => PromiseLike<{ error: { message: string } | null }>) {
    setBusy(true); setError(null);
    const { error: e } = await action();
    setBusy(false);
    if (e) setError(/foreign key/i.test(e.message) ? 'This rule has flags. Turn it off instead.' : e.message);
    await load();
  }

  const db = supabase();
  const kind = FIELDS[field].kind;
  const allowed = kind === 'number' ? ['below', 'above', 'is', 'is_empty'] : ['is', 'is_not', 'same_2_visits', 'is_empty'];
  const pickField = (f: string) => {
    setField(f); setValue('');
    setComparison(FIELDS[f].kind === 'number' ? 'below' : 'is');
  };
  const valueInput = (v: string, set: (x: string) => void, f: string, label: string) => {
    const k = FIELDS[f]?.kind;
    if (k === 'yesno') return <select aria-label={label} value={v} onChange={(e) => set(e.target.value)}><option value="">Pick</option><option value="true">Yes</option><option value="false">No</option></select>;
    if (k === 'choice') return <select aria-label={label} value={v} onChange={(e) => set(e.target.value)}><option value="">Pick</option>{FIELDS[f].choices!.map((c) => <option key={c} value={c}>{c}</option>)}</select>;
    return <input aria-label={label} type="number" value={v} onChange={(e) => set(e.target.value)} style={{ width: 110 }} />;
  };

  async function test(r: Rule) {
    setError(null);
    const { data, error: e } = await db.rpc('test_rule', { p_rule: r.id, p_value: samples[r.id] ?? '' });
    if (e) { setError(e.message); return; }
    setResults((x) => ({ ...x, [r.id]: data ? 'Match: would flag' : 'No match' }));
    await load();
  }

  return (
    <>
      <h1>Rules</h1>
      <span className="hint">One rule, one check. Test it, then turn it on.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}

      <form className="card row" onSubmit={(e) => {
        e.preventDefault();
        if (!companyId) return;
        if (comparison !== 'is_empty' && value === '') { setError('Enter a value.'); return; }
        run(() => db.from('rules').insert({
          company_id: companyId, crop: crop || null, stage: stage || null, field_id: field, comparison,
          value: comparison === 'is_empty' ? null : value, action, action_arg: message.trim() || null,
        })).then(() => { setValue(''); setMessage(''); });
      }}>
        <label style={{ flex: '1 1 130px' }}>Crop
          <select value={crop} onChange={(e) => setCrop(e.target.value)}><option value="">All</option>{CROPS.map((c) => <option key={c} value={c}>{CROP_LABEL[c]}</option>)}</select>
        </label>
        <label style={{ flex: '1 1 140px' }}>Stage
          <select value={stage} onChange={(e) => setStage(e.target.value)}><option value="">Any</option>{STAGES.map((s) => <option key={s} value={s}>{STAGE_LABEL[s]}</option>)}</select>
        </label>
        <label style={{ flex: '1 1 190px' }}>When
          <select value={field} onChange={(e) => pickField(e.target.value)}>{Object.entries(FIELDS).map(([k, v]) => <option key={k} value={k}>{v.label}</option>)}</select>
        </label>
        <label style={{ flex: '1 1 170px' }}>Check
          <select value={comparison} onChange={(e) => setComparison(e.target.value)}>{allowed.map((c) => <option key={c} value={c}>{COMPARE[c]}</option>)}</select>
        </label>
        {comparison !== 'is_empty' && <label style={{ flex: '0 1 120px' }}>Value{valueInput(value, setValue, field, 'Value')}</label>}
        <label style={{ flex: '1 1 210px' }}>Then
          <select value={action} onChange={(e) => setAction(e.target.value)}>{Object.entries(ACTIONS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select>
        </label>
        <label style={{ flex: '2 1 240px' }}>Message
          <input value={message} maxLength={80} placeholder="Low fruit set" onChange={(e) => setMessage(e.target.value)} />
        </label>
        <button className="btn" disabled={busy}><Icon name="plus" />Add rule</button>
      </form>

      <div className="tablebox">
        <table>
          <thead><tr><th>Rule</th><th>Where</th><th>Then</th><th>Test value</th><th>Status</th><th></th></tr></thead>
          <tbody>
            {rules.map((r) => (
              <tr key={r.id}>
                <td>{show(r)}</td>
                <td>{r.crop ? CROP_LABEL[r.crop] : 'All crops'} · {r.stage ? STAGE_LABEL[r.stage] ?? r.stage : 'Any stage'}</td>
                <td>{ACTIONS[r.action] ?? r.action}{r.action_arg ? `: ${r.action_arg}` : ''}</td>
                <td>
                  <div className="row" style={{ flexWrap: 'nowrap', gap: 8, alignItems: 'center' }}>
                    {valueInput(samples[r.id] ?? '', (x) => setSamples((s) => ({ ...s, [r.id]: x })), r.field_id, 'Test value')}
                    <button className="btn ghost" disabled={busy} onClick={() => test(r)}><Icon name="check" size={16} />Test</button>
                    {results[r.id] && <span className="hint">{results[r.id]}</span>}
                  </div>
                </td>
                <td>{r.enabled
                  ? <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" size={16} />On</span>
                  : <span className="tag" style={{ color: 'var(--mut)' }}><Icon name="pause" size={16} />{r.tested_at ? 'Off' : 'Not tested'}</span>}</td>
                <td>
                  <div className="row" style={{ flexWrap: 'nowrap', gap: 8 }}>
                    <button className="btn ghost" disabled={busy || (!r.enabled && !r.tested_at)}
                      onClick={() => run(() => db.from('rules').update({ enabled: !r.enabled }).eq('id', r.id))}>
                      <Icon name={r.enabled ? 'pause' : 'check'} size={16} />{r.enabled ? 'Turn off' : 'Turn on'}
                    </button>
                    <button className="btn ghost" disabled={busy} onClick={() => {
                      if (window.confirm('Delete this rule?')) run(() => db.from('rules').delete().eq('id', r.id));
                    }}><Icon name="x" size={16} />Delete</button>
                  </div>
                </td>
              </tr>
            ))}
            {rules.length === 0 && <tr><td colSpan={6} className="hint">No rules yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Flags show on the Lots page. Rules apply to new visits only.</span>
    </>
  );
}
