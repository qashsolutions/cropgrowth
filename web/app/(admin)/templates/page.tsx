'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import {
  CROPS, CROP_LABEL, DAY0, DEFAULT_SETTINGS, DRAFT_CROPS, DEFAULT_STAGE_DAYS, STAGES, STAGE_LABEL, checkStageDays, type StageDays,
} from '@/lib/defaults';

export default function Templates() {
  const [companyId, setCompanyId] = useState<string | null>(null);
  const [crop, setCrop] = useState<string>('tomato');
  const [days, setDays] = useState<StageDays>(DEFAULT_STAGE_DAYS.tomato);
  const [sample, setSample] = useState(DEFAULT_SETTINGS.sample_plants);
  const [tolerance, setTolerance] = useState(DEFAULT_SETTINGS.gps_tolerance_m);
  const [custom, setCustom] = useState(false);
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async (c: string) => {
    const db = supabase();
    setError(null); setSaved(false);
    const co = await db.from('companies').select('id').maybeSingle();
    if (co.error) { setError(co.error.message); return; }
    setCompanyId(co.data?.id ?? null);
    const t = await db.from('crop_templates').select('stage_days,settings').eq('crop', c).maybeSingle();
    if (t.error) { setError(t.error.message); return; }
    setCustom(!!t.data);
    setDays((t.data?.stage_days as StageDays) ?? DEFAULT_STAGE_DAYS[c]);
    setSample(t.data?.settings?.sample_plants ?? DEFAULT_SETTINGS.sample_plants);
    setTolerance(t.data?.settings?.gps_tolerance_m ?? DEFAULT_SETTINGS.gps_tolerance_m);
  }, []);

  useEffect(() => { load(crop); }, [crop, load]);

  function setDay(stage: string, index: 0 | 1, value: string) {
    const next: StageDays = { ...days, [stage]: [...days[stage]] as [number, number] };
    next[stage][index] = value === '' ? NaN : Number(value);
    setDays(next); setSaved(false);
  }

  async function save() {
    const problem = checkStageDays(days)
      ?? (sample >= 1 ? null : 'Sample plants must be 1 or more.')
      ?? (tolerance >= 1 ? null : 'GPS distance must be 1 m or more.');
    if (problem) { setError(problem); return; }
    if (!companyId) return;
    setBusy(true); setError(null);
    const { error: e } = await supabase().from('crop_templates').upsert(
      { company_id: companyId, crop, stage_days: days, settings: { sample_plants: sample, gps_tolerance_m: tolerance }, updated_at: new Date().toISOString() },
      { onConflict: 'company_id,crop' });
    setBusy(false);
    if (e) setError(e.message); else { setSaved(true); setCustom(true); }
  }

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
        <h1>Templates</h1>
        <button className="btn" disabled={busy} onClick={save}><Icon name="check" />Save</button>
      </div>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {saved && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />Saved.</span>}

      <div className="row">
        <label style={{ flex: '0 1 220px' }}>Crop
          <select value={crop} onChange={(e) => setCrop(e.target.value)}>
            {CROPS.map((c) => <option key={c} value={c}>{CROP_LABEL[c]}</option>)}
          </select>
        </label>
        <span className="hint">{custom ? 'Your saved values.' : 'Built-in defaults. Not saved yet.'}</span>
      </div>

      <h2><Icon name="clock" size={16} />Stage days</h2>
      <span className="hint">Days after {DAY0[crop]}. Officers can change per lot.</span>
      {DRAFT_CROPS.includes(crop) && !custom && <span className="err"><Icon name="alert" />Draft days for this crop. Check and save your own.</span>}
      <div className="tablebox">
        <table>
          <thead><tr><th>Stage</th><th>From</th><th>To</th></tr></thead>
          <tbody>
            {STAGES.map((s) => (
              <tr key={s}>
                <td>{STAGE_LABEL[s]}</td>
                {[0, 1].map((i) => (
                  <td key={i}>
                    <input type="number" min={0} style={{ width: 90 }} aria-label={`${STAGE_LABEL[s]} ${i ? 'to' : 'from'} day`}
                      value={Number.isNaN(days[s]?.[i]) ? '' : days[s]?.[i] ?? ''} onChange={(e) => setDay(s, i as 0 | 1, e.target.value)} />
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <button className="btn ghost" style={{ alignSelf: 'flex-start' }} onClick={() => { setDays(DEFAULT_STAGE_DAYS[crop]); setSaved(false); }}>
        <Icon name="clock" size={16} />Reset to defaults
      </button>

      <h2><Icon name="list" size={16} />Visit settings</h2>
      <div className="card row">
        <label style={{ flex: '1 1 180px' }}>Sample plants
          <input type="number" min={1} value={sample} onChange={(e) => { setSample(Number(e.target.value)); setSaved(false); }} />
        </label>
        <label style={{ flex: '1 1 180px' }}>On-site distance, m
          <input type="number" min={1} value={tolerance} onChange={(e) => { setTolerance(Number(e.target.value)); setSaved(false); }} />
        </label>
        <span className="hint" style={{ flexBasis: '100%' }}>Required and optional fields come next.</span>
      </div>
    </>
  );
}
