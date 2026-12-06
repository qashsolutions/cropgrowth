'use client';
import { useEffect, useState } from 'react';
import { Icon } from './Icon';
import { loadPlans, planPoints, priceLadder, rupees, rupeesRounded, type Plan } from '@/lib/plan';

// The public price list. It reads the same plans table that the limits are enforced from.
export function Plans() {
  const [plans, setPlans] = useState<Plan[]>([]);
  const [state, setState] = useState<'loading' | 'ready' | 'failed'>('loading');
  useEffect(() => { loadPlans().then((r) => { setPlans(r.plans.filter((p) => p.public)); setState(r.error ? 'failed' : 'ready'); }); }, []);

  if (state === 'failed') return <p className="err"><Icon name="alert" />Prices could not load. Please refresh.</p>;
  if (state === 'loading') return <p className="hint">Loading prices</p>;
  const ladder = priceLadder(plans), split = (p: Plan) => ladder.find((x) => x.plan.key === p.key);
  return (
    <>
    <div className="mk-grid">
      {plans.map((p) => { const x = split(p); return (
        <div className="mk-card" key={p.key}>
          <h3>{p.label}</h3>
          {p.price_inr !== null
            ? <div><span className="mk-price">{rupees(p.price_inr)}</span><span className="hint"> a {p.period}</span></div>
            : <div><span className="mk-price">Talk to us</span></div>}
          {x && <p style={{ margin: 0 }}><strong>{rupeesRounded(x.officerEach)}</strong> per officer a year{x.offPct > 0 ? `, ${x.offPct}% less` : ''}.</p>}
          <p>{p.note}</p>
          <ul className="mk-list">
            {planPoints(p).map((y) => <li key={y}><Icon name="check" size={18} /><span>{y}</span></li>)}
          </ul>
          {p.price_inr === null && <a className="btn ghost" href="#ask" style={{ textDecoration: 'none', alignSelf: 'flex-start' }}><Icon name="mail" />Ask for a price</a>}
        </div>
      ); })}
    </div>
    {ladder.length > 1 && (
      <div className="mk-card" style={{ marginTop: 16, overflowX: 'auto' }}>
        <h3><Icon name="trend" size={18} /> Bigger teams pay less per officer</h3>
        <p className="hint" style={{ margin: 0 }}>The admin is {rupees(ladder[0].plan.admin_price_inr!)} a year on every plan.</p>
        <table className="mk-table">
          <thead><tr><th>Plan</th><th>Per officer a year</th><th>Less per officer</th><th>Price a year</th><th>Each officer added costs</th><th>Photo storage</th></tr></thead>
          <tbody>
            {ladder.map((x) => (
              <tr key={x.plan.key}>
                <td><strong>{x.plan.label}</strong></td>
                <td>{rupeesRounded(x.officerEach)}</td>
                <td>{x.offPct > 0 ? `${x.offPct}%` : '—'}</td>
                <td>{rupees(x.plan.price_inr!)}</td>
                <td>{x.addedEach === null ? '—' : rupeesRounded(x.addedEach)}</td>
                <td>{x.plan.storage_gb} GB</td>
              </tr>
            ))}
          </tbody>
        </table>
        <p className="hint" style={{ margin: 0 }}>Moving up, each extra officer costs less than one on your plan now.</p>
      </div>
    )}
    </>
  );
}
