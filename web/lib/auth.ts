// The one place that knows how sign-in works.
// Today: email link. Later: passkeys on cropgrowth.app. Callers do not change.
import { supabase } from './supabase';
import type { PlanAccess } from './plan';

export type Access = { email: string; role: string; superadmin: boolean; plan: PlanAccess | null } | null;

export async function sendSignInLink(email: string) {
  const { error } = await supabase().auth.signInWithOtp({
    email: email.trim().toLowerCase(),
    options: { emailRedirectTo: `${window.location.origin}/users` },
  });
  return error ? error.message : null;
}

// Returns who is signed in and their role. Links a first-time user to their invite.
export async function currentAccess(): Promise<Access> {
  const { data } = await supabase().auth.getSession();
  const user = data.session?.user;
  if (!user) return null;
  const db = supabase();
  const [{ data: role }, { data: owner }] = await Promise.all([db.rpc('accept_invite'), db.rpc('is_superadmin')]);
  const { data: plan } = await db.rpc('my_access');      // after accept_invite, so a first-time user has a company
  // One log entry per browser session. Storage can be blocked, so guard it.
  try {
    const key = `signin-logged-${user.id}`;
    if (!window.sessionStorage.getItem(key)) {
      window.sessionStorage.setItem(key, '1');
      await db.rpc('log_sign_in', { p_device: 'web' });
    }
  } catch { /* logging must never block sign-in */ }
  return { email: user.email ?? '', role: (role as string) ?? 'none', superadmin: owner === true, plan: (plan as PlanAccess | null) ?? null };
}

export async function signOut() {
  await supabase().auth.signOut();
}
