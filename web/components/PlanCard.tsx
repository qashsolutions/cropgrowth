'use client';
import { Icon } from './Icon';
import { useAccess } from '@/lib/access-context';
import { gb, showDate } from '@/lib/plan';

// "Your plan": what the company is on, how much it has used, and when it ends.
export function PlanCard() {
  const a = useAccess()?.plan;
  if (!a) return null;
  const used = (n: number, of: number, what: string) => (
    <span className="tag" style={{ color: n >= of ? 'var(--warn)' : 'var(--ink)' }}><Icon name={n >= of ? 'alert' : 'check'} size={16} />{n} of {of} {what}</span>
  );
  const ends = a.state === 'trial' ? `Trial ends ${showDate(a.trial_ends_on)}`
    : a.state === 'grace' ? `Access stops after ${showDate(a.grace_ends_on)}`
    : a.paid_until ? `Paid until ${showDate(a.paid_until)}` : 'No end date';
  return (
    <>
      <h2><Icon name="target" size={16} />Your plan</h2>
      <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
        <div className="row" style={{ alignItems: 'center' }}>
          <strong>{a.plan_label}</strong>
          <span className="tag" style={{ color: a.state === 'grace' ? 'var(--warn)' : 'var(--mut)' }}><Icon name="cal" size={16} />{ends}</span>
        </div>
        <div className="row" style={{ alignItems: 'center' }}>
          {used(a.admins_used, a.admin_seats, 'admin seats')}
          {used(a.officers_used, a.officer_seats, 'officer seats')}
          <span className="tag" style={{ color: a.storage_full ? 'var(--warn)' : 'var(--ink)' }}><Icon name={a.storage_full ? 'alert' : 'cam'} size={16} />{gb(a.storage_bytes)} of {a.storage_gb} GB photos</span>
        </div>
        <span className="hint">{a.visits_per_day} visits per officer each day. {a.photos_per_visit} photos per visit, {a.max_photo_mb} MB each.</span>
        <span className="hint">Seats count people plus open invites. Storage updates every 10 minutes.</span>
        <span className="hint">Need more seats or storage? Ask us.</span>
      </div>
    </>
  );
}
