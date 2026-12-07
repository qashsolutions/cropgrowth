'use client';
import { useEffect, useState } from 'react';
import { Icon } from './Icon';
import { loadPlans, priceLadder, rupees, rupeesRounded, type Plan, type PlanPrice } from '@/lib/plan';

// The public price list, as one slider: pick how many field officers you have, see the plan that fits.
// Every number comes from the plans table (the same rows the limits are enforced from). This page only adds and divides.
export function Plans() {
  const [plans, setPlans] = useState<Plan[]>([]);
  const [state, setState] = useState<'loading' | 'ready' | 'failed'>('loading');
  const [n, setN] = useState(5);
  useEffect(() => { loadPlans().then((r) => { setPlans(r.plans.filter((p) => p.public)); setState(r.error ? 'failed' : 'ready'); }); }, []);

  if (state === 'failed') return <p className="err"><Icon name="alert" />Prices could not load. Please refresh.</p>;
  if (state === 'loading') return <p className="hint">Loading prices</p>;

  const ladder = priceLadder(plans).sort((a, b) => a.plan.officer_seats - b.plan.officer_seats);
  const custom = plans.find((p) => p.custom);
  if (!ladder.length) return null;
  const most = ladder[ladder.length - 1].plan.officer_seats, max = custom ? most + 1 : most;
  const count = Math.min(Math.max(n, 1), max);
  const fit: PlanPrice | undefined = ladder.find((x) => x.plan.officer_seats >= count);
  const base = ladder[0], maxStorage = ladder[ladder.length - 1].plan.storage_gb;
  const fill = `${((count - 1) / Math.max(1, max - 1)) * 100}%`;
  const set = (v: number) => setN(Math.min(Math.max(v, 1), max));
  const common = base.plan;

  return (
    <div className="pz">
      <div className="pz-pick">
        <div className="pz-q">
          <span className="pz-label">How many field officers?</span>
          <div className="pz-count">
            <button type="button" className="pz-step" aria-label="One fewer officer" onClick={() => set(count - 1)} disabled={count <= 1}><Icon name="minus" size={18} /></button>
            <output className="pz-num" aria-live="polite">{fit ? count : `${most + 1}+`}</output>
            <button type="button" className="pz-step" aria-label="One more officer" onClick={() => set(count + 1)} disabled={count >= max}><Icon name="plus" size={18} /></button>
          </div>
        </div>
        <input type="range" className="pz-range" min={1} max={max} step={1} value={count} onChange={(e) => set(Number(e.target.value))}
          aria-label="Number of field officers" aria-valuetext={fit ? `${count} field officers` : `More than ${most} field officers`} style={{ ['--fill' as string]: fill }} />
        <div className="pz-ticks" aria-hidden="true">
          {ladder.map((x) => (
            <button type="button" key={x.plan.key} tabIndex={-1} onClick={() => set(x.plan.officer_seats)} className={fit?.plan.key === x.plan.key ? 'on' : ''}
              style={{ left: `${((x.plan.officer_seats - 1) / Math.max(1, max - 1)) * 100}%` }}>{x.plan.officer_seats}</button>
          ))}
          {custom && <button type="button" tabIndex={-1} onClick={() => set(max)} className={!fit ? 'on' : ''} style={{ left: '100%' }}>{most + 1}+</button>}
        </div>

        {!fit && (
          <div className="pz-team">
            <div className="pz-row">
              <span className="pz-who admin"><Icon name="building" size={18} /></span>
              <span><strong>{most + 1} or more officers</strong><span className="hint"> · we set seats and storage with you</span></span>
            </div>
          </div>
        )}
        {fit && (
          <div className="pz-team">
            <div className="pz-row">
              <span className="pz-who admin"><Icon name="user" size={18} /></span>
              <span><strong>1 admin</strong><span className="hint"> · same price on every plan</span></span>
            </div>
            <div className="pz-row">
              <span className="pz-seats" aria-label={`${count} officers, ${fit.plan.officer_seats} seats`}>
                {Array.from({ length: fit.plan.officer_seats }, (_, i) => <span key={i} className={i < count ? 'pz-dot on' : 'pz-dot'}><Icon name="user" size={14} /></span>)}
              </span>
            </div>
            <span className="hint">{fit.plan.officer_seats > count ? `${fit.plan.officer_seats - count} more ${fit.plan.officer_seats - count === 1 ? 'seat is' : 'seats are'} free on this plan.` : 'Every seat on this plan is used.'}</span>
          </div>
        )}
      </div>

      <div className="pz-price">
        {fit ? (
          <>
            <span className="mk-badge">{fit.plan.label} plan</span>
            <div><span className="pz-big">{rupees(fit.plan.price_inr!)}</span><span className="pz-per"> a year</span></div>
            <span className="hint">About {rupeesRounded(fit.plan.price_inr! / 12)} a month, paid yearly.</span>
            <div className="pz-lines">
              <div className="pz-line"><span><Icon name="lock" size={16} />Admin</span><span>{rupees(fit.plan.admin_price_inr!)}</span></div>
              <div className="pz-line"><span><Icon name="user" size={16} />{fit.plan.officer_seats} officers × {rupeesRounded(fit.officerEach)}</span><span>{rupees(fit.plan.price_inr! - fit.plan.admin_price_inr!)}</span></div>
              <div className="pz-line"><span><Icon name="cam" size={16} />Photo storage</span><span>{fit.plan.storage_gb} GB</span></div>
              <div className="pz-bar" aria-hidden="true"><span style={{ width: `${(fit.plan.storage_gb / maxStorage) * 100}%` }} /></div>
            </div>
            {fit.offPct > 0
              ? <span className="pz-save"><Icon name="trend" size={16} />{fit.offPct}% less per officer. You save {rupeesRounded((base.officerEach - fit.officerEach) * fit.plan.officer_seats)} a year.</span>
              : <span className="hint">Add more officers. Each one costs less.</span>}
            <a className="btn" href="#ask" style={{ textDecoration: 'none' }}><Icon name="check" />Start the 30-day trial</a>
          </>
        ) : (
          <>
            <span className="mk-badge">{custom?.label}</span>
            <div><span className="pz-big">Talk to us</span></div>
            <span className="hint">{custom?.note}</span>
            <div className="pz-lines">
              <div className="pz-line"><span><Icon name="user" size={16} />Seats</span><span>To fit your team</span></div>
              <div className="pz-line"><span><Icon name="cam" size={16} />Photo storage</span><span>To fit your team</span></div>
            </div>
            <a className="btn" href="#ask" style={{ textDecoration: 'none' }}><Icon name="mail" />Ask for a price</a>
          </>
        )}
      </div>

      <div className="pz-all">
        <span className="pz-label">Every plan has</span>
        <ul>
          <li><Icon name="check" size={16} />{common.visits_per_day} visits per officer a day</li>
          <li><Icon name="check" size={16} />{common.photos_per_visit} photos per visit, {common.max_photo_mb} MB each</li>
          <li><Icon name="check" size={16} />All features</li>
          <li><Icon name="check" size={16} />{common.trial_days}-day free trial</li>
        </ul>
      </div>
    </div>
  );
}
