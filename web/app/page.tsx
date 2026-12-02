import Link from 'next/link';
import { Icon } from '@/components/Icon';
import { Help } from '@/components/Help';
import { AskForm } from '@/components/AskForm';
import { Phone } from '@/components/Phone';

const VALUE = [
  ['alert', 'No more missed visits', 'Each plot is due once a week. You see who is late, today.'],
  ['flag', 'Catch risk early', 'Low fruit set or a poor crop raises a flag. You act before harvest, not after.'],
  ['lock', 'A record you can trust', 'Every visit has a time, a GPS check and a photo. It cannot be edited later.'],
] as const;

const STEPS = [
  ['AddPlot', 'Mark the plot', 'Stand in the field. One tap saves the GPS pin.'],
  ['NewLot', 'Start the lot', 'Pick the hybrid and parent seed. Stage days are set for you.'],
  ['Visit', 'Visit each week', 'The app shows the right form for the stage. Fruit set is worked out for you.'],
  ['Receipt', 'Harvest to lab', 'Record pickings, seed received and the lab result. The lot is complete.'],
] as const;

const GROUPS = [
  ['For owners', 'chart', false, [
    ['Lots board', 'Every lot, its stage and its next visit on one page.'],
    ['Late visits first', 'The list starts with what needs you most.'],
    ['Flags you choose', 'Set your own rules. Get told when a lot breaks one.'],
    ['Export to CSV', 'Take your data into Excel whenever you like.'],
  ]],
  ['For field officers', 'phone', true, [
    ['Works with no signal', 'Record in the field. It syncs when you are back in range.'],
    ['Short, clear forms', 'Only the fields for today’s stage. Required ones are marked.'],
    ['This week’s list', 'Open the app and see who to visit.'],
    ['Notes and photos', 'Add anything the form did not ask.'],
  ]],
  ['For admins', 'gear', false, [
    ['Your stages, your days', 'Set stage timing per crop. Officers adjust per plot.'],
    ['People and seats', 'Invite by email. Revoke in one click.'],
    ['Hybrids and parent lots', 'One list, so every lot traces back to its seed.'],
    ['Eleven vegetable crops', 'Tomato, chilli and okra first. Eight more are set up.'],
  ]],
] as const;

const TRUST = [
  ['phone', 'One account, one phone', 'A login cannot be shared across phones.', true],
  ['pin', 'On-site check', 'The server compares each visit with the plot’s GPS pin.', true],
  ['cam', 'Selfie at each visit', 'Shows who made the visit. Seen only when a flag is reviewed.', true],
  ['lock', 'Your data stays yours', 'Each company’s records are kept apart by database rules.', false],
  ['clock', 'Sign-ins are logged', 'Each sign-in is saved with its time and device.', false],
  ['check', 'No AI guesswork', 'Every number is a fixed sum you can check by hand.', false],
] as const;

const PLANS = [
  { name: 'Seasonal', price: '₹5,000', per: 'a season', note: 'Try one season after your trial', points: ['1 admin', 'Up to 3 field officers', 'One season: kharif or rabi', 'All features'] },
  { name: 'Starter', price: '₹1,08,000', per: 'a year', note: '₹9,000 a month, billed yearly', points: ['1 admin', 'Up to 10 field officers', 'All features'] },
  { name: 'Growth', price: '₹3,00,000', per: 'a year', note: 'For larger teams', points: ['2 admins', 'Up to 50 field officers', 'All features'] },
];

const API = [
  'Read your lots, visits and flags.',
  'Send lab results from your own system.',
  'One key per company. The same access rules apply.',
];

export default function Home() {
  return (
    <div className="mk">
      <header className="mk-nav">
        <div className="mk-wrap">
          <Link href="/" className="mk-brand">Cropgrowth</Link>
          <nav className="mk-links" aria-label="Main">
            <a href="#how">How it works</a>
            <a href="#features">Features</a>
            <a href="#pricing">Pricing</a>
            <a href="#api">API</a>
            <a href="#help">Help</a>
            <Link href="/users" className="btn ghost" style={{ minHeight: 44 }}><Icon name="user" />Sign in</Link>
          </nav>
        </div>
      </header>

      <main>
        <div className="mk-wrap mk-hero">
          <div>
            <span className="mk-eyebrow"><Icon name="leaf" size={16} />Hybrid seed production</span>
            <h1>Know every seed plot, every week.</h1>
            <p className="mk-lead">Your field officers record each visit on their phone. You see every lot, every late visit and every risk in one place.</p>
            <div className="mk-cta">
              <a href="#ask" className="btn"><Icon name="check" />Try free for a month</a>
              <a href="#how" className="btn ghost"><Icon name="phone" />See how it works</a>
            </div>
            <span className="hint">Built for vegetable crops. We start with Tomato, Chilli and Okra.</span>
          </div>
          <Phone screen="Main" label="This week’s visits" large />
        </div>

        <section className="mk-sec alt" aria-labelledby="why">
          <div className="mk-wrap">
            <h2 className="big" id="why">Seed is lost in the weeks nobody checks.</h2>
            <p className="mk-lead" style={{ marginBottom: 28 }}>Paper forms and spreadsheets tell you what happened. Cropgrowth tells you while you can still fix it.</p>
            <div className="mk-grid">
              {VALUE.map(([icon, title, text]) => (
                <div className="mk-card" key={title}>
                  <span className="mk-ico"><Icon name={icon} size={22} /></span>
                  <h3>{title}</h3><p>{text}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        <section className="mk-sec" id="how" aria-labelledby="how-h">
          <div className="mk-wrap">
            <h2 className="big" id="how-h">From seed to lab result, in four steps.</h2>
            <p className="mk-lead">One lot is one grower’s plot, one hybrid, one season. Everything hangs off it.</p>
            <div className="mk-steps">
              {STEPS.map(([screen, title, text], i) => (
                <div className="mk-step" key={screen}>
                  <Phone screen={screen} label={title} />
                  <span className="mk-num">{i + 1}</span>
                  <h3>{title}</h3><p>{text}</p>
                </div>
              ))}
            </div>
            <p className="hint" style={{ textAlign: 'center', marginTop: 24 }}>Screens show sample data. The Android app is being built.</p>
          </div>
        </section>

        <section className="mk-sec alt" id="features" aria-labelledby="feat-h">
          <div className="mk-wrap">
            <h2 className="big" id="feat-h">What each person gets.</h2>
            <div className="mk-grid" style={{ marginTop: 28 }}>
              {GROUPS.map(([title, icon, app, items]) => (
                <div className="mk-card" key={title}>
                  <span className="mk-ico"><Icon name={icon} size={22} /></span>
                  <h3>{title}</h3>
                  {app && <span className="mk-tag"><Icon name="phone" size={14} />With the Android app</span>}
                  <ul className="mk-list">
                    {items.map(([name, text]) => (
                      <li key={name}><Icon name="check" size={18} /><span><strong>{name}.</strong> {text}</span></li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>
          </div>
        </section>

        <section className="mk-sec" aria-labelledby="trust-h">
          <div className="mk-wrap">
            <h2 className="big" id="trust-h">Built so the record holds up.</h2>
            <p className="mk-lead" style={{ marginBottom: 28 }}>A visit only counts if it happened, at the plot, by the right person.</p>
            <div className="mk-grid three">
              {TRUST.map(([icon, title, text, app]) => (
                <div className="mk-card" key={title}>
                  <span className="mk-ico"><Icon name={icon} size={22} /></span>
                  <h3>{title}</h3>
                  {app && <span className="mk-tag"><Icon name="phone" size={14} />With the Android app</span>}
                  <p>{text}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        <section className="mk-sec alt" id="pricing" aria-labelledby="price-h">
          <div className="mk-wrap">
            <h2 className="big" id="price-h">Simple pricing.</h2>
            <p className="mk-lead" style={{ marginBottom: 28 }}>Pay by team size. Every plan has every feature. Every plan starts with a 30-day trial.</p>
            <div className="mk-grid">
              {PLANS.map((p) => (
                <div className="mk-card" key={p.name}>
                  <h3>{p.name}</h3>
                  <div><span className="mk-price">{p.price}</span>{p.per && <span className="hint"> {p.per}</span>}</div>
                  <p>{p.note}</p>
                  <ul className="mk-list">
                    {p.points.map((x) => <li key={x}><Icon name="check" size={18} /><span>{x}</span></li>)}
                  </ul>
                </div>
              ))}
            </div>
            <div className="mk-card" style={{ marginTop: 16 }}>
              <h3>Founders plan</h3>
              <p>The first 10 companies get 50% off the Growth plan. It needs a 4-year plan. New features during your term are included.</p>
            </div>
            <p className="hint" style={{ marginTop: 12 }}>After the trial, you pay up front, for a season or a year. Prices are in Indian rupees. Taxes are extra.</p>
          </div>
        </section>

        <section className="mk-sec" id="api" aria-labelledby="api-h">
          <div className="mk-wrap" style={{ display: 'flex', flexWrap: 'wrap', gap: 32, alignItems: 'flex-start' }}>
            <div style={{ flex: '1 1 360px', display: 'flex', flexDirection: 'column', gap: 12 }}>
              <span className="mk-badge warn">Coming soon</span>
              <h2 className="big" id="api-h" style={{ marginBottom: 0 }}>An API for your own systems.</h2>
              <p className="mk-lead">Your seed data should not be stuck in one app. We are building an API so it can flow into your ERP and reports.</p>
            </div>
            <div className="mk-card" style={{ flex: '1 1 320px' }}>
              <span className="mk-ico"><Icon name="code" size={22} /></span>
              <h3>What it will do</h3>
              <ul className="mk-list">
                {API.map((x) => <li key={x}><Icon name="check" size={18} /><span>{x}</span></li>)}
              </ul>
            </div>
          </div>
        </section>

        <section className="mk-sec alt" id="help" aria-labelledby="help-h">
          <div className="mk-wrap" style={{ maxWidth: 820 }}>
            <h2 className="big" id="help-h">Questions, answered.</h2>
            <p className="mk-lead" style={{ marginBottom: 24 }}>Type a word. Pick a result. We take you there.</p>
            <Help />
          </div>
        </section>

        <section className="mk-sec" id="ask" aria-labelledby="ask-h">
          <div className="mk-wrap" style={{ maxWidth: 820 }}>
            <h2 className="big" id="ask-h">Ask us. Or try it free.</h2>
            <p className="mk-lead" style={{ marginBottom: 24 }}>Ask a question or request a feature. You can always try the app free for a month.</p>
            <AskForm />
          </div>
        </section>
      </main>

      <footer className="mk-foot">
        <div className="mk-wrap">
          <span>© 2026 Cropgrowth</span>
          <Link href="/users">Sign in</Link>
        </div>
      </footer>
    </div>
  );
}
