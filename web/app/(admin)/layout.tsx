'use client';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { currentAccess, signOut, type Access } from '@/lib/auth';
import { supabase } from '@/lib/supabase';
import { AccessContext } from '@/lib/access-context';
import { accessNotice, allowed as planAllows, endedText } from '@/lib/plan';

const MENU = [
  ['/home', 'Home', 'building'], ['/overview', 'Overview', 'chart'], ['/insights', 'Insights', 'trend'], ['/plan', 'Plan', 'target'],
  ['/users', 'Users', 'user'],
  ['/organisers', 'Organisers', 'pin'], ['/templates', 'Templates', 'list'], ['/quality', 'Quality', 'check'], ['/receipts', 'Receipts', 'scale'], ['/hybrids', 'Hybrids', 'leaf'],
  ['/lots', 'Lots', 'chart'], ['/rules', 'Rules', 'rule'], ['/import', 'Import', 'up'], ['/export', 'Export', 'down'], ['/settings', 'Settings', 'gear'],
] as const;

export default function AdminLayout({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const path = usePathname();
  const [access, setAccess] = useState<Access | 'loading'>('loading');
  const [menu, setMenu] = useState(false);

  useEffect(() => {
    let live = true;
    const check = async () => {
      const a = await currentAccess();
      if (!live) return;
      if (!a) router.replace('/login'); else setAccess(a);
    };
    check();
    const { data } = supabase().auth.onAuthStateChange(() => { check(); });
    return () => { live = false; data.subscription.unsubscribe(); };
  }, [router]);

  if (access === 'loading' || access === null) return <div className="center"><span className="hint">Loading</span></div>;

  const isAdmin = ['owner', 'admin', 'manager'].includes(access.role);
  const isOfficer = access.role === 'officer';
  const allowed = isAdmin || isOfficer || access.superadmin;
  if (isOfficer && path !== '/lots') { router.replace('/lots'); return <div className="center"><span className="hint">Loading</span></div>; }
  // Rule R16: once the trial or plan and its grace period are over, the company's pages are closed.
  if (allowed && !access.superadmin && access.plan && !planAllows(access.plan)) {
    const t = endedText(access.plan);
    return (
      <div className="center">
        <div className="card" style={{ maxWidth: 440, display: 'flex', flexDirection: 'column', gap: 12, padding: 28 }}>
          <h1>{t.head}</h1>
          <span className="err"><Icon name="lock" />{t.line}</span>
          <span className="hint">Your records are kept. Subscribe to open them again.</span>
          <span className="hint">Signed in as {access.email}</span>
          <Link className="btn" href="/#ask" style={{ textDecoration: 'none' }}><Icon name="mail" />Ask us to subscribe</Link>
          <button className="btn ghost" onClick={async () => { await signOut(); router.replace('/login'); }}><Icon name="out" />Sign out</button>
        </div>
      </div>
    );
  }
  const notice = accessNotice(access.plan);
  if (!allowed) {
    return (
      <div className="center">
        <div className="card" style={{ maxWidth: 420, display: 'flex', flexDirection: 'column', gap: 12, padding: 28 }}>
          <h1>No access</h1>
          <span className="hint">This email has no invite.</span>
          <span className="hint">Signed in as {access.email}</span>
          <button className="btn ghost" onClick={async () => { await signOut(); router.replace('/login'); }}><Icon name="out" />Sign out</button>
        </div>
      </div>
    );
  }

  return (
    <div className="shell">
      <nav className={`side${menu ? ' open' : ''}`} aria-label="Main">
        <div className="side-top">
          <Link href="/" className="brand" style={{ minHeight: 0, textDecoration: 'none' }}>Cropgrowth</Link>
          <button type="button" className="btn ghost menu-btn" aria-expanded={menu} aria-controls="side-items" onClick={() => setMenu(!menu)}>
            <Icon name={menu ? 'x' : 'menu'} />{menu ? 'Close' : 'Menu'}
          </button>
        </div>
        <div className="side-items" id="side-items" onClick={(e) => { if ((e.target as HTMLElement).closest('a')) setMenu(false); }}>
        {access.superadmin && (
          <>
            <Link href="/owner" className={path === '/owner' ? 'on' : ''}><Icon name="building" size={20} />Companies</Link>
            <Link href="/help" className={path === '/help' ? 'on' : ''}><Icon name="help" size={20} />Help</Link>
          </>
        )}
        {isOfficer && <Link href="/lots" className={path === '/lots' ? 'on' : ''}><Icon name="chart" size={20} />My lots</Link>}
        {isAdmin && MENU.map(([href, label, icon]) => (
          <Link key={href} href={href} className={path === href ? 'on' : ''}><Icon name={icon} size={20} />{label}</Link>
        ))}
        <div style={{ flexGrow: 1, minHeight: 16 }} />
        <span className="hint" style={{ padding: '0 12px' }}>{access.email}</span>
        <button className="btn ghost" style={{ margin: '8px 12px 0' }} onClick={async () => { await signOut(); router.replace('/login'); }}>
          <Icon name="out" />Sign out
        </button>
        </div>
      </nav>
      <main className="main">
        {notice && <span className={notice.warn ? 'err noprint' : 'hint noprint'}><Icon name={notice.warn ? 'alert' : 'clock'} />{notice.text}</span>}
        <AccessContext.Provider value={access}>{children}</AccessContext.Provider>
      </main>
    </div>
  );
}
