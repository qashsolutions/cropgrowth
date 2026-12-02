// Turns rows into CSV text. A nested "data" object (visit stage fields) becomes one column per field ID.
// One flat row per record: a nested "data" object becomes one column per field ID. Shared by CSV and Excel.
export function flatten(rows: Record<string, unknown>[]): Record<string, unknown>[] {
  return rows.map((r) => {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(r)) {
      if (k === 'data' && v && typeof v === 'object' && !Array.isArray(v)) Object.assign(out, v as object);
      else out[k] = v && typeof v === 'object' ? JSON.stringify(v) : v;
    }
    return out;
  });
}

export function toCsv(rows: Record<string, unknown>[]): string {
  const flat = flatten(rows);
  const cols = [...new Set(flat.flatMap((r) => Object.keys(r)))];
  const cell = (v: unknown) => {
    if (v === null || v === undefined) return '';
    let s = String(v);
    // Stop spreadsheet formulas running, but leave plain negative numbers alone.
    if (/^[=+\-@]/.test(s) && !/^-?\d+(\.\d+)?$/.test(s)) s = `'${s}`;
    return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  };
  return [cols.join(','), ...flat.map((r) => cols.map((c) => cell(r[c])).join(','))].join('\n');
}
