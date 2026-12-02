// The server returns at most 1,000 rows per request. A Growth-size company has more
// (2,500 lots, 40,000 visits), so large reads are fetched page by page.
type Page = PromiseLike<{ data: unknown; error: { message: string } | null }>;

export async function fetchAll<T>(page: (from: number, to: number) => Page, size = 1000, max = 100000): Promise<{ data: T[]; error: { message: string } | null }> {
  const out: T[] = [];
  for (let from = 0; from < max; from += size) {
    const { data, error } = await page(from, from + size - 1);
    if (error) return { data: out, error };
    const rows = (data as T[]) ?? [];
    out.push(...rows);
    if (rows.length < size) break;
  }
  return { data: out, error: null };
}
