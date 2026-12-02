'use client';
import { useEffect, useMemo, useRef, useState } from 'react';
import { Icon } from './Icon';
import { supabase } from '@/lib/supabase';

type Faq = { id: string; section: string; question: string; answer: string; sort: number };
type Hit = { key: string; label: string; where: string; icon: string; target: string; faq?: string };

// Parts of this page a search can jump to.
const PLACES: { label: string; target: string; words: string }[] = [
  { label: 'How it works', target: 'how', words: 'how it works steps flow plot lot visit harvest lab' },
  { label: 'Features', target: 'features', words: 'features owners admins field officers what you get' },
  { label: 'Pricing', target: 'pricing', words: 'pricing price cost plans seasonal starter growth enterprise founders trial rupees' },
  { label: 'API', target: 'api', words: 'api erp systems integration' },
  { label: 'Ask us', target: 'ask', words: 'ask us contact question feature request trial message' },
];
const slug = (s: string) => `help-${s.toLowerCase().replace(/[^a-z0-9]+/g, '-')}`;

// Plain word matching. Every typed word must appear. No AI.
function find(query: string, faqs: Faq[]): Hit[] {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean);
  if (words.length === 0) return [];
  const has = (text: string) => words.every((w) => text.includes(w));
  const scored: { hit: Hit; score: number }[] = [];
  for (const p of PLACES) {
    const label = p.label.toLowerCase();
    if (has(`${label} ${p.words}`)) scored.push({ score: label.startsWith(words[0]) ? 0 : 3, hit: { key: `p-${p.target}`, label: p.label, where: 'On this page', icon: 'list', target: p.target } });
  }
  for (const sec of [...new Set(faqs.map((f) => f.section))]) {
    if (has(sec.toLowerCase())) scored.push({ score: 1, hit: { key: `s-${sec}`, label: sec, where: 'Help topic', icon: 'help', target: slug(sec) } });
  }
  for (const f of faqs) {
    const q = f.question.toLowerCase();
    const score = q.startsWith(words[0]) ? 1 : has(q) ? 2 : has(`${q} ${f.answer.toLowerCase()} ${f.section.toLowerCase()}`) ? 4 : -1;
    if (score >= 0) scored.push({ score, hit: { key: `f-${f.id}`, label: f.question, where: f.section, icon: 'help', target: `faq-${f.id}`, faq: f.id } });
  }
  return scored.sort((a, b) => a.score - b.score).slice(0, 7).map((x) => x.hit);
}

export function Help() {
  const [faqs, setFaqs] = useState<Faq[]>([]);
  const [state, setState] = useState<'loading' | 'ready' | 'failed'>('loading');
  const [query, setQuery] = useState('');
  const [show, setShow] = useState(false);
  const [active, setActive] = useState(0);
  const [open, setOpen] = useState<Set<string>>(new Set());
  const box = useRef<HTMLDivElement>(null);

  useEffect(() => {
    supabase().from('faqs').select('id, section, question, answer, sort').order('sort').order('question')
      .then(({ data, error }) => {
        if (error) { setState('failed'); return; }
        setFaqs((data as Faq[]) ?? []); setState('ready');
      });
  }, []);
  useEffect(() => {
    const away = (e: MouseEvent) => { if (box.current && !box.current.contains(e.target as Node)) setShow(false); };
    document.addEventListener('mousedown', away);
    return () => document.removeEventListener('mousedown', away);
  }, []);

  const sections = useMemo(() => {
    const map = new Map<string, Faq[]>();
    for (const f of faqs) map.set(f.section, [...(map.get(f.section) ?? []), f]);
    return [...map.entries()];
  }, [faqs]);
  const hits = useMemo(() => find(query, faqs), [query, faqs]);

  function go(h: Hit) {
    setShow(false); setQuery(h.label);
    if (h.faq) setOpen((o) => new Set(o).add(h.faq!));
    // Wait one frame so an opened answer is on screen before the scroll.
    requestAnimationFrame(() => {
      const el = document.getElementById(h.target);
      if (!el) return;
      el.scrollIntoView({ behavior: 'smooth', block: 'start' });
      (el.querySelector('summary') ?? el).focus?.({ preventScroll: true });
    });
  }
  function keys(e: React.KeyboardEvent) {
    if (e.key === 'Escape') { setShow(false); return; }
    if (hits.length === 0) return;
    if (e.key === 'ArrowDown') { e.preventDefault(); setShow(true); setActive((a) => (a + 1) % hits.length); }
    if (e.key === 'ArrowUp') { e.preventDefault(); setShow(true); setActive((a) => (a - 1 + hits.length) % hits.length); }
    if (e.key === 'Enter') { e.preventDefault(); go(hits[Math.min(active, hits.length - 1)]); }
  }
  const listOpen = show && query.trim().length > 0;

  return (
    <>
      <div className="mk-search" ref={box}>
        <label htmlFor="help-search">Search help</label>
        <div className="mk-search-box">
          <Icon name="search" size={20} />
          <input id="help-search" type="search" role="combobox" autoComplete="off" placeholder="Try: trial, GPS, export"
            aria-expanded={listOpen} aria-controls="help-hits" aria-autocomplete="list"
            aria-activedescendant={listOpen && hits[active] ? `hit-${hits[active].key}` : undefined}
            value={query} onChange={(e) => { setQuery(e.target.value); setShow(true); setActive(0); }}
            onFocus={() => setShow(true)} onKeyDown={keys} />
        </div>
        {listOpen && (
          <ul id="help-hits" role="listbox" className="mk-hits">
            {hits.map((h, i) => (
              <li key={h.key} id={`hit-${h.key}`} role="option" aria-selected={i === active} className={i === active ? 'on' : ''}
                onMouseEnter={() => setActive(i)} onMouseDown={(e) => { e.preventDefault(); go(h); }}>
                <Icon name={h.icon} size={18} /><span>{h.label}</span><span className="hint">{h.where}</span>
              </li>
            ))}
            {hits.length === 0 && (
              <li role="option" aria-selected={false} className="none"
                onMouseDown={(e) => { e.preventDefault(); go({ key: 'ask', label: query, where: '', icon: 'mail', target: 'ask' }); }}>
                <Icon name="mail" size={18} /><span>No match. Ask us below.</span>
              </li>
            )}
          </ul>
        )}
      </div>

      {state === 'loading' && <p className="hint">Loading questions</p>}
      {state === 'failed' && <p className="err"><Icon name="alert" />Questions did not load. Ask us below.</p>}
      {state === 'ready' && faqs.length === 0 && <p className="hint">No questions yet. Ask us below.</p>}

      <div className="mk-faq">
        {sections.map(([name, items]) => (
          <section key={name} id={slug(name)} aria-label={name}>
            <h3><Icon name="help" size={18} />{name}</h3>
            {items.map((f) => (
              <details key={f.id} id={`faq-${f.id}`} open={open.has(f.id)}
                onToggle={(e) => { const isOpen = (e.target as HTMLDetailsElement).open; setOpen((o) => { const n = new Set(o); if (isOpen) n.add(f.id); else n.delete(f.id); return n; }); }}>
                <summary><span>{f.question}</span><Icon name="plus" size={18} /></summary>
                <p>{f.answer}</p>
              </details>
            ))}
          </section>
        ))}
      </div>
    </>
  );
}
