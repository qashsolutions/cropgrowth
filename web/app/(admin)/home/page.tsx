'use client';
import { useEffect, useState } from 'react';
import { HomeView } from '@/components/HomeView';
import { supabase } from '@/lib/supabase';
import { fetchAll } from '@/lib/fetchAll';
import type { TreeLot } from '@/lib/tree';

// The admin's home: a picture of the whole company, then one level at a time.
// Company, state, field officer, organiser, grower, lot. Click a card to open it.
// Rows come from the server (company_tree). This page only counts, adds up and draws.
export default function Home() {
  const [rows, setRows] = useState<TreeLot[]>([]);
  const [company, setCompany] = useState('Your company');
  const [state, setState] = useState<'loading' | 'ready' | 'failed'>('loading');

  useEffect(() => {
    type Pin = { id: string; pin_lat: number; pin_lng: number };
    Promise.all([
      fetchAll<TreeLot>((a, b) => supabase().rpc('company_tree').order('id').range(a, b)),
      fetchAll<Pin>((a, b) => supabase().rpc('lot_pins').order('id').range(a, b)),
    ]).then(([tree, pins]) => {
      const at = new Map(pins.data.map((p) => [p.id, p]));
      setRows(tree.data.map((l) => ({ ...l, pin_lat: at.get(l.id)?.pin_lat ?? null, pin_lng: at.get(l.id)?.pin_lng ?? null })));
      setState(tree.error ? 'failed' : 'ready');
    });
    supabase().rpc('my_brand').then(({ data }) => { const b = Array.isArray(data) ? data[0] : data; if (b?.name) setCompany(b.name); });
  }, []);
  return <HomeView rows={rows} company={company} state={state} />;
}

