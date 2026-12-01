// Built-in defaults. Must match spec/crop_templates.json in the repo root.
// Starting estimates only; admins change them per crop, officers per lot.
export type StageDays = Record<string, [number, number]>;

export const STAGES = ['vegetative', 'crossing', 'preharvest', 'harvest'] as const;
export const STAGE_LABEL: Record<string, string> = {
  vegetative: 'Vegetative', crossing: 'Crossing', preharvest: 'Pre-harvest', harvest: 'Harvest',
};
export const CROPS = ['tomato', 'chilli', 'okra'] as const;
export const CROP_LABEL: Record<string, string> = { tomato: 'Tomato', chilli: 'Chilli', okra: 'Okra' };
export const DAY0: Record<string, string> = { tomato: 'transplant', chilli: 'transplant', okra: 'sowing' };

export const DEFAULT_STAGE_DAYS: Record<string, StageDays> = {
  tomato: { vegetative: [0, 29], crossing: [30, 70], preharvest: [71, 84], harvest: [85, 120] },
  chilli: { vegetative: [0, 39], crossing: [40, 85], preharvest: [86, 94], harvest: [95, 150] },
  okra: { vegetative: [0, 39], crossing: [40, 74], preharvest: [75, 79], harvest: [80, 115] },
};
export const DEFAULT_SETTINGS = { sample_plants: 10, gps_tolerance_m: 50 };

// Stages must start at day 0, run in order, and leave no gap or overlap.
export function checkStageDays(days: StageDays): string | null {
  let expected = 0;
  for (const s of STAGES) {
    const [from, to] = days[s] ?? [NaN, NaN];
    if (!Number.isInteger(from) || !Number.isInteger(to)) return `${STAGE_LABEL[s]}: enter whole numbers.`;
    if (from !== expected) return `${STAGE_LABEL[s]} must start on day ${expected}.`;
    if (to < from) return `${STAGE_LABEL[s]}: "To" is before "From".`;
    expected = to + 1;
  }
  return null;
}
