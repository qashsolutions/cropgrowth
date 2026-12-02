// Reads a spreadsheet the user picked (.xlsx or .csv) in the browser. Nothing is sent anywhere until they press Import.
// An .xlsx file is a zip of XML files; fflate opens the zip. Only the first sheet is read. No AI.
import { strFromU8, unzipSync } from 'fflate';

export type SheetRow = Record<string, string>;
export const MAX_FILE_BYTES = 5 * 1024 * 1024;
export const MAX_ROWS = 5000;

// "Received kg" and "received_kg " both become "received_kg".
export const key = (s: string) => s.trim().toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_|_$/g, '');

function table(lines: string[][]): SheetRow[] {
  const rows = lines.filter((l) => l.some((c) => c.trim() !== ''));
  if (rows.length === 0) return [];
  const head = rows[0].map(key);
  return rows.slice(1).map((l) => Object.fromEntries(head.map((h, i) => [h, (l[i] ?? '').trim()]).filter(([h]) => h !== '')));
}

function csv(text: string): string[][] {
  const out: string[][] = [];
  let row: string[] = [], cell = '', quoted = false;
  const s = text.replace(/^﻿/, '');
  for (let i = 0; i < s.length; i++) {
    const ch = s[i];
    if (quoted) {
      if (ch === '"' && s[i + 1] === '"') { cell += '"'; i++; } else if (ch === '"') quoted = false; else cell += ch;
    } else if (ch === '"') quoted = true;
    else if (ch === ',') { row.push(cell); cell = ''; }
    else if (ch === '\n' || ch === '\r') { if (ch === '\r' && s[i + 1] === '\n') i++; row.push(cell); out.push(row); row = []; cell = ''; }
    else cell += ch;
  }
  row.push(cell); out.push(row);
  return out;
}

const colIndex = (ref: string) => [...ref.replace(/[^A-Z]/g, '')].reduce((n, c) => n * 26 + c.charCodeAt(0) - 64, 0) - 1;

function xlsx(bytes: Uint8Array): string[][] {
  const wanted = /^xl\/(sharedStrings\.xml|worksheets\/sheet\d+\.xml)$/;
  // Skip anything that unpacks to a huge size (a "zip bomb").
  const files = unzipSync(bytes, { filter: (f) => wanted.test(f.name) && f.originalSize < 40 * 1024 * 1024 });
  const xml = (name: string) => new DOMParser().parseFromString(strFromU8(files[name]), 'application/xml');
  const sheetName = Object.keys(files).filter((n) => n.includes('worksheets/')).sort((a, b) => Number(a.match(/\d+/)![0]) - Number(b.match(/\d+/)![0]))[0];
  if (!sheetName) throw new Error('No sheet found in this file.');
  const text = (el: Element) => [...el.getElementsByTagName('t')].filter((t) => t.parentElement?.tagName !== 'rPh').map((t) => t.textContent ?? '').join('');
  const shared = files['xl/sharedStrings.xml'] ? [...xml('xl/sharedStrings.xml').getElementsByTagName('si')].map(text) : [];
  const out: string[][] = [];
  for (const r of [...xml(sheetName).getElementsByTagName('row')]) {
    const line: string[] = [];
    for (const c of [...r.getElementsByTagName('c')]) {
      const i = colIndex(c.getAttribute('r') ?? '');
      const type = c.getAttribute('t');
      const v = c.getElementsByTagName('v')[0]?.textContent ?? '';
      const value = type === 's' ? shared[Number(v)] ?? '' : type === 'inlineStr' ? text(c) : v;
      if (i >= 0 && i < 60) line[i] = value;
    }
    out.push(Array.from(line, (v) => v ?? ''));
    if (out.length > MAX_ROWS + 50) break;
  }
  return out;
}

export async function readSheet(file: File): Promise<{ rows: SheetRow[]; error: string | null }> {
  try {
    if (file.size > MAX_FILE_BYTES) return { rows: [], error: 'This file is over 5 MB. Split it.' };
    const name = file.name.toLowerCase();
    const bytes = new Uint8Array(await file.arrayBuffer());
    const isZip = bytes[0] === 0x50 && bytes[1] === 0x4b;
    if (!isZip && !name.endsWith('.csv')) return { rows: [], error: 'Use an Excel (.xlsx) or CSV file.' };
    const rows = table(isZip ? xlsx(bytes) : csv(new TextDecoder().decode(bytes)));
    if (rows.length === 0) return { rows: [], error: 'No rows found under the heading row.' };
    if (rows.length > MAX_ROWS) return { rows: [], error: `Over ${MAX_ROWS} rows. Split the file.` };
    return { rows, error: null };
  } catch (e) {
    return { rows: [], error: e instanceof Error && e.message.startsWith('No sheet') ? e.message : 'This file could not be read.' };
  }
}
