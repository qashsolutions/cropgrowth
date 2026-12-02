'use client';
import { useCallback, useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';
import { useAccess } from '@/lib/access-context';

type Faq = { id: string; section: string; question: string; answer: string; sort: number; published: boolean };
const BLANK = { id: null as string | null, section: '', question: '', answer: '', sort: 1, published: true };

export default function HelpAdmin() {
  const access = useAccess();
  const [faqs, setFaqs] = useState<Faq[]>([]);
  const [f, setF] = useState(BLANK);
  const [busy, setBusy] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  const load = useCallback(async () => {
    const { data, error: e } = await supabase().rpc('sa_faqs');
    if (e) setError(e.message); else setFaqs(((data as Faq[]) ?? []).sort((x, y) => x.sort - y.sort));
    setLoaded(true);
  }, []);
  useEffect(() => { if (access?.superadmin) load(); }, [access, load]);

  async function save(row: typeof BLANK) {
    setBusy(true); setError(null); setSaved(false);
    const { error: e } = await supabase().rpc('sa_save_faq', {
      p_id: row.id, p_section: row.section, p_question: row.question, p_answer: row.answer, p_sort: row.sort, p_published: row.published,
    });
    setBusy(false);
    if (e) { setError(e.message); return false; }
    setSaved(true); await load(); return true;
  }
  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (await save(f)) setF(BLANK);
  }

  if (!access?.superadmin) return <><h1>Help questions</h1><span className="hint">Only the product owner can edit these.</span></>;
  const sections = [...new Set(faqs.map((x) => x.section))];

  return (
    <>
      <h1>Help questions</h1>
      <span className="hint">These show on the public website. Changes go live at once.</span>

      <form className="card" onSubmit={submit} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
        <div className="row">
          <label style={{ flex: '1 1 200px' }}>Section
            <input required maxLength={40} list="faq-sections" value={f.section} onChange={(e) => setF({ ...f, section: e.target.value })} />
            <datalist id="faq-sections">{sections.map((s) => <option key={s} value={s} />)}</datalist>
          </label>
          <label style={{ flex: '0 1 100px' }}>Order
            <input type="number" min={0} value={f.sort} onChange={(e) => setF({ ...f, sort: Number(e.target.value) })} />
          </label>
        </div>
        <label>Question<input required maxLength={160} value={f.question} onChange={(e) => setF({ ...f, question: e.target.value })} /></label>
        <label>Answer
          <textarea required maxLength={600} value={f.answer} onChange={(e) => setF({ ...f, answer: e.target.value })}
            style={{ height: 96, padding: 12, border: '1px solid #8E998B', borderRadius: 10, font: 'inherit', resize: 'vertical' }} />
        </label>
        <div className="row" style={{ alignItems: 'center' }}>
          <button className="btn" disabled={busy}><Icon name={f.id ? 'check' : 'plus'} />{f.id ? 'Save changes' : 'Add question'}</button>
          {f.id && <button type="button" className="btn ghost" onClick={() => setF(BLANK)}><Icon name="x" />Cancel</button>}
          {saved && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" size={16} />Saved</span>}
          {error && <span className="err"><Icon name="alert" />{error}</span>}
        </div>
      </form>

      <div className="tablebox">
        <table>
          <thead><tr><th>Section</th><th>Order</th><th>Question</th><th>Answer</th><th>On site</th><th></th></tr></thead>
          <tbody>
            {faqs.map((x) => (
              <tr key={x.id}>
                <td>{x.section}</td><td>{x.sort}</td>
                <td style={{ whiteSpace: 'normal' }}>{x.question}</td>
                <td style={{ whiteSpace: 'normal' }}>{x.answer}</td>
                <td>{x.published
                  ? <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" size={16} />Shown</span>
                  : <span className="tag" style={{ color: 'var(--mut)' }}><Icon name="pause" size={16} />Hidden</span>}</td>
                <td>
                  <div className="row" style={{ flexWrap: 'nowrap', gap: 8 }}>
                    <button className="btn ghost" style={{ minHeight: 36 }} disabled={busy} onClick={() => { setF({ ...x }); window.scrollTo({ top: 0, behavior: 'smooth' }); }}><Icon name="rule" size={16} />Edit</button>
                    <button className="btn ghost" style={{ minHeight: 36 }} disabled={busy} onClick={() => save({ ...x, published: !x.published })}>
                      <Icon name={x.published ? 'pause' : 'check'} size={16} />{x.published ? 'Hide' : 'Show'}
                    </button>
                  </div>
                </td>
              </tr>
            ))}
            {loaded && faqs.length === 0 && <tr><td colSpan={6} className="hint">No questions yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Lower order shows first. A section sits with its first question.</span>
    </>
  );
}
