// Plans and what a company may do. The numbers live in the database `plans` table and nowhere else:
// the pricing page, the Companies page and the "Your plan" card all read them through this file.
import { supabase } from './supabase';

export type Plan = {
  key: string; label: string; public: boolean; needs_subscription: boolean; custom: boolean; price_inr: number | null; period: string; note: string | null;
  admin_seats: number; officer_seats: number; storage_gb: number; visits_per_day: number; photos_per_visit: number; max_photo_mb: number;
  trial_days: number; grace_days: number; admin_price_inr: number | null;
};

// What my_access() returns for the signed-in person's company (rule R16).
export type PlanAccess = {
  state: 'active' | 'trial' | 'grace' | 'trial_ended' | 'plan_ended' | 'suspended';
  company: string; plan: string; plan_label: string; needs_subscription: boolean;
  trial_ends_on: string; paid_until: string | null; ended_on: string; grace_ends_on: string; days_left: number | null;
  admin_seats: number; officer_seats: number; admins_used: number; officers_used: number;
  storage_gb: number; storage_bytes: number; storage_full: boolean; visits_per_day: number; photos_per_visit: number; max_photo_mb: number;
};

export async function loadPlans(): Promise<{ plans: Plan[]; error: string | null }> {
  const { data, error } = await supabase().from('plans').select('*').order('sort');
  return { plans: (data as Plan[]) ?? [], error: error?.message ?? null };
}

export const rupees = (n: number) => `₹${n.toLocaleString('en-IN')}`;
export const showDate = (d: string) => new Date(`${d}T00:00:00Z`).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });
export const gb = (bytes: number) => (bytes / 1073741824).toFixed(bytes < 107374182 ? 2 : 1);
const many = (n: number, one: string) => `${n} ${one}${n === 1 ? '' : 's'}`;

// The price split shown on the pricing page. Only adds and divides the numbers in the plans table.
export type PlanPrice = { plan: Plan; officerEach: number; offPct: number; addedEach: number | null };
export function priceLadder(plans: Plan[]): PlanPrice[] {
  const priced = plans.filter((p) => p.price_inr !== null && p.admin_price_inr !== null && p.officer_seats > 0 && p.period === 'year');
  const base = priced.length ? (priced[0].price_inr! - priced[0].admin_price_inr!) / priced[0].officer_seats : 0;
  return priced.map((p, i) => {
    const officerEach = (p.price_inr! - p.admin_price_inr!) / p.officer_seats, prev = priced[i - 1];
    return { plan: p, officerEach, offPct: base ? Math.round((1 - officerEach / base) * 100) : 0,
      addedEach: prev ? (p.price_inr! - prev.price_inr!) / (p.officer_seats - prev.officer_seats) : null };
  });
}
const round100 = (n: number) => Math.round(n / 100) * 100;
export const rupeesRounded = (n: number) => rupees(round100(n));

// The quota lines shown wherever a plan is described.
export function planPoints(p: Plan): string[] {
  // A custom plan's seats and storage are agreed per company, so no numbers are promised here.
  if (p.custom) return ['Seats to fit your team', 'Photo storage to fit your team', `${p.visits_per_day} visits per officer each day`, `${p.photos_per_visit} photos per visit, ${p.max_photo_mb} MB each`, 'All features'];
  return [
    many(p.admin_seats, 'admin'),
    `Up to ${many(p.officer_seats, 'field officer')}`,
    `${p.storage_gb} GB photo storage`,
    `${p.visits_per_day} visits per officer each day`,
    `${p.photos_per_visit} photos per visit, ${p.max_photo_mb} MB each`,
    ...(p.period === 'season' ? ['One season: kharif or rabi'] : []),
    'All features',
  ];
}

export const allowed = (a: PlanAccess | null) => !a || ['active', 'trial', 'grace'].includes(a.state);

// One short line for the top of the admin pages, or null when there is nothing to say.
export function accessNotice(a: PlanAccess | null): { text: string; warn: boolean } | null {
  if (!a) return null;
  const days = a.days_left ?? 0;
  if (a.state === 'trial') return { text: `Free trial. ${days === 0 ? 'Today is the last day.' : `${many(days, 'day')} left.`}`, warn: days <= 7 };
  if (a.state === 'grace') return { text: `Your ${a.paid_until ? 'plan' : 'trial'} has ended. Access stops after ${showDate(a.grace_ends_on)}.`, warn: true };
  if (a.state === 'active' && a.paid_until && days <= 14) return { text: `Your plan ends on ${showDate(a.paid_until)}.`, warn: true };
  if (a.storage_full) return { text: 'Photo storage is full. New photos will not upload.', warn: true };
  return null;
}

export function endedText(a: PlanAccess): { head: string; line: string } {
  if (a.state === 'suspended') return { head: 'Account paused', line: 'This company account is paused.' };
  if (a.state === 'plan_ended') return { head: 'Plan ended', line: `Your plan ended on ${showDate(a.ended_on)}.` };
  return { head: 'Trial ended', line: `Your trial ended on ${showDate(a.ended_on)}.` };
}
