'use client';
import { useEffect, useState } from 'react';
import { Icon } from '@/components/Icon';
import { supabase } from '@/lib/supabase';

type Organiser = { id: string; code: string; name: string; village: string; taluk: string | null; district: string; state: string; pincode: string | null; mobile: string | null; email: string | null };

// Organisers are the local contacts for groups of growers. Field officers add them in the phone app.
export default function Organisers() {
  const [rows, setRows] = useState<Organiser[]>([]);
  const [growers, setGrowers] = useState<Record<string, number>>({});
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const db = supabase();
    Promise.all([
      db.from('organisers').select('id,code,name,village,taluk,district,state,pincode,mobile,email').order('code'),
      db.from('growers').select('organiser_id').not('organiser_id', 'is', null),
    ]).then(([o, g]) => {
      const problem = o.error ?? g.error;
      if (problem) setError(problem.message);
      setRows((o.data as Organiser[]) ?? []);
      const count: Record<string, number> = {};
      for (const r of (g.data as { organiser_id: string }[]) ?? []) count[r.organiser_id] = (count[r.organiser_id] ?? 0) + 1;
      setGrowers(count);
      setLoaded(true);
    });
  }, []);

  return (
    <>
      <h1>Organisers</h1>
      <span className="hint">Local contacts for your growers. Officers add them in the phone app.</span>
      {error && <span className="err"><Icon name="alert" />{error}</span>}
      <div className="tablebox">
        <table>
          <thead><tr><th>Code</th><th>Name</th><th>Village</th><th>Taluk</th><th>District</th><th>State</th><th>Pincode</th><th>Mobile</th><th>Growers</th></tr></thead>
          <tbody>
            {rows.map((o) => (
              <tr key={o.id}>
                <td>{o.code}</td><td>{o.name}</td><td>{o.village}</td><td>{o.taluk ?? ''}</td><td>{o.district}</td><td>{o.state}</td>
                <td>{o.pincode ?? ''}</td><td>{o.mobile ?? ''}</td><td>{growers[o.id] ?? 0}</td>
              </tr>
            ))}
            {loaded && rows.length === 0 && <tr><td colSpan={9} className="hint">No organisers yet.</td></tr>}
          </tbody>
        </table>
      </div>
      <span className="hint">Download the full list on the Export page.</span>
    </>
  );
}
