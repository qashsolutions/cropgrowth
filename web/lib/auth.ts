// The one place that knows how sign-in works.
// Today: email link. Later: passkeys on cropgrowth.app. Callers do not change.
import { supabase } from './supabase';

export type Access = { email: string; role: string } | null;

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
  const { data: role } = await supabase().rpc('accept_invite');
  return { email: user.email ?? '', role: (role as string) ?? 'none' };
}

export async function signOut() {
  await supabase().auth.signOut();
}
