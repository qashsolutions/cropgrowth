'use client';
import { useEffect, useState } from 'react';
import { Icon } from './Icon';
import { loadPlans, planPoints, rupees, type Plan } from '@/lib/plan';

// The public price list. It reads the same plans table that the limits are enforced from.
export function Plans() {
  const [plans, setPlans] = useState<Plan[]>([]);
  const [state, setState] = useState<'loading' | 'ready' | 'failed'>('loading');
  useEffect(() => { loadPlans().then((r) => { setPlans(r.plans.filter((p) => p.public)); setState(r.error ? 'failed' : 'ready'); }); }, []);

  if (state === 'failed') return <p className="err"><Icon name="alert" />Prices could not load. Please refresh.</p>;
  if (state === 'loading') return <p className="hint">Loading prices</p>;
  return (
    <div className="mk-grid">
      {plans.map((p) => (
        <div className="mk-card" key={p.key}>
          <h3>{p.label}</h3>
          <div>{p.price_inr !== null && <span className="mk-price">{rupees(p.price_inr)}</span>}<span className="hint"> a {p.period}</span></div>
          <p>{p.note}</p>
          <ul className="mk-list">
            {planPoints(p).map((x) => <li key={x}><Icon name="check" size={18} /><span>{x}</span></li>)}
          </ul>
        </div>
      ))}
    </div>
  );
}
