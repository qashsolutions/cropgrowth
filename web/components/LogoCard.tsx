'use client';
import { useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';

// The space the phone gives the logo and the name. The picture is fitted inside the square, never cropped.
export const LOGO = { box: 72, minSide: 256, maxSide: 1024, maxBytes: 500 * 1024, types: { 'image/png': 'png', 'image/jpeg': 'jpg', 'image/webp': 'webp' } as Record<string, string> };
export const NAME_MAX = 40;

export function logoUrl(path: string | null | undefined) {
  return path ? supabase().storage.from('company-logos').getPublicUrl(path).data.publicUrl : null;
}

function sides(file: File): Promise<{ w: number; h: number }> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file), img = new Image();
    img.onload = () => { URL.revokeObjectURL(url); resolve({ w: img.naturalWidth, h: img.naturalHeight }); };
    img.onerror = () => { URL.revokeObjectURL(url); reject(new Error('bad')); };
    img.src = url;
  });
}

// The admin puts up the company logo here. Officers see it, with the name, at the top of the app and on receipts.
export function LogoCard({ companyId, name, path, canEdit, onSaved }: { companyId: string; name: string; path: string | null; canEdit: boolean; onSaved: () => void }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [note, setNote] = useState<string | null>(null);
  const url = logoUrl(path);

  async function pick(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]; e.target.value = '';
    if (!file) return;
    setError(null); setNote(null);
    const ext = LOGO.types[file.type];
    if (!ext) { setError('Use a PNG, JPG or WebP picture.'); return; }
    if (file.size > LOGO.maxBytes) { setError('The file is too big. Keep it under 500 KB.'); return; }
    let size: { w: number; h: number };
    try { size = await sides(file); } catch { setError('That file is not a picture.'); return; }
    if (Math.min(size.w, size.h) < LOGO.minSide || Math.max(size.w, size.h) > LOGO.maxSide) { setError(`Each side must be ${LOGO.minSide} to ${LOGO.maxSide} pixels.`); return; }
    setBusy(true);
    const db = supabase(), to = `${companyId}/logo-${Date.now()}.${ext}`;
    const up = await db.storage.from('company-logos').upload(to, file, { contentType: file.type, cacheControl: '31536000' });
    const set = up.error ? null : await db.rpc('set_company_logo', { p_path: to });
    setBusy(false);
    if (up.error ?? set?.error) { setError((up.error ?? set!.error)!.message); return; }
    setNote('Logo saved. Phones get it at their next sync.'); onSaved();
  }
  async function remove() {
    setBusy(true); setError(null);
    const { error: e } = await supabase().rpc('set_company_logo', { p_path: null });
    setBusy(false);
    if (e) setError(e.message); else { setNote('Logo removed.'); onSaved(); }
  }

  return (
    <div className="card" style={{ display: 'grid', gap: 12 }}>
      <span className="hint">Officers see this at the top of the app.</span>
      {/* The same space the phone gives: a 72 by 72 square for the logo, two lines for the name. */}
      <div style={{ display: 'flex', alignItems: 'center', gap: 12, minHeight: LOGO.box, maxWidth: 358, padding: 12, border: '1px dashed var(--line)', borderRadius: 12 }}>
        {url
          ? <img src={url} alt={`${name} logo`} width={LOGO.box} height={LOGO.box} style={{ objectFit: 'contain', flex: 'none' }} />
          : <span aria-hidden="true" style={{ width: LOGO.box, height: LOGO.box, flex: 'none', display: 'grid', placeItems: 'center', border: '1px solid var(--line)', borderRadius: 8, color: 'var(--mut)' }}><Icon name="building" size={24} /></span>}
        <strong style={{ fontSize: 20, lineHeight: '26px', display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>{name}</strong>
      </div>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      {note && <span className="tag" style={{ color: 'var(--grn)' }}><Icon name="check" />{note}</span>}
      {canEdit && (
        <div className="row">
          <label className="btn" style={{ cursor: 'pointer' }}><Icon name="up" />{url ? 'Change logo' : 'Add logo'}
            <input type="file" accept="image/png,image/jpeg,image/webp" disabled={busy} onChange={pick} style={{ position: 'absolute', width: 1, height: 1, opacity: 0 }} />
          </label>
          {url && <button className="btn ghost" disabled={busy} onClick={remove}><Icon name="x" />Remove logo</button>}
        </div>
      )}
      <span className="hint">PNG, JPG or WebP. Under 500 KB.</span>
      <span className="hint">Each side {LOGO.minSide} to {LOGO.maxSide} pixels. Square works best.</span>
      <span className="hint">The name can be {NAME_MAX} letters. It shows on two lines.</span>
    </div>
  );
}
