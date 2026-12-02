// Built-in defaults. Must match spec/crop_templates.json in the repo root.
// Starting estimates only; admins change them per crop, officers per lot.
export type StageDays = Record<string, [number, number]>;

export const STAGES = ['vegetative', 'crossing', 'preharvest', 'harvest'] as const;
export const STAGE_LABEL: Record<string, string> = {
  vegetative: 'Vegetative', crossing: 'Crossing', preharvest: 'Pre-harvest', harvest: 'Harvest',
};
export const CROPS = ['tomato', 'chilli', 'okra', 'watermelon', 'cucumber', 'bitter_gourd', 'ridge_gourd', 'snake_gourd', 'onion', 'capsicum', 'sweet_corn'] as const;
export const CROP_LABEL: Record<string, string> = {
  tomato: 'Tomato', chilli: 'Chilli', okra: 'Okra', watermelon: 'Watermelon', cucumber: 'Cucumber', bitter_gourd: 'Bitter gourd',
  ridge_gourd: 'Ridge gourd', snake_gourd: 'Snake gourd', onion: 'Onion', capsicum: 'Capsicum', sweet_corn: 'Sweet corn',
};
// The seed company's 2-letter crop codes (spec/rules.md, R11).
export const CROP_CODE: Record<string, string> = {
  chilli: 'HP', okra: 'OK', tomato: 'TO', watermelon: 'WM', cucumber: 'CU', bitter_gourd: 'BG', ridge_gourd: 'RG', snake_gourd: 'SG', onion: 'ON', capsicum: 'CA', sweet_corn: 'SC',
};
export const DAY0: Record<string, string> = {
  tomato: 'transplant', chilli: 'transplant', capsicum: 'transplant', onion: 'transplant',
  okra: 'sowing', watermelon: 'sowing', cucumber: 'sowing', bitter_gourd: 'sowing', ridge_gourd: 'sowing', snake_gourd: 'sowing', sweet_corn: 'sowing',
};
// Stage days for these crops are drafts until the seed company confirms them.
export const DRAFT_CROPS = ['watermelon', 'cucumber', 'bitter_gourd', 'ridge_gourd', 'snake_gourd', 'onion', 'capsicum', 'sweet_corn'];

export const DEFAULT_STAGE_DAYS: Record<string, StageDays> = {
  tomato: { vegetative: [0, 29], crossing: [30, 70], preharvest: [71, 84], harvest: [85, 120] },
  chilli: { vegetative: [0, 39], crossing: [40, 85], preharvest: [86, 94], harvest: [95, 150] },
  okra: { vegetative: [0, 39], crossing: [40, 74], preharvest: [75, 79], harvest: [80, 115] },
  watermelon: { vegetative: [0, 34], crossing: [35, 60], preharvest: [61, 80], harvest: [81, 110] },
  cucumber: { vegetative: [0, 29], crossing: [30, 55], preharvest: [56, 75], harvest: [76, 100] },
  bitter_gourd: { vegetative: [0, 39], crossing: [40, 75], preharvest: [76, 90], harvest: [91, 130] },
  ridge_gourd: { vegetative: [0, 39], crossing: [40, 75], preharvest: [76, 95], harvest: [96, 135] },
  snake_gourd: { vegetative: [0, 39], crossing: [40, 75], preharvest: [76, 95], harvest: [96, 135] },
  onion: { vegetative: [0, 59], crossing: [60, 100], preharvest: [101, 120], harvest: [121, 150] },
  capsicum: { vegetative: [0, 39], crossing: [40, 85], preharvest: [86, 94], harvest: [95, 150] },
  sweet_corn: { vegetative: [0, 44], crossing: [45, 65], preharvest: [66, 85], harvest: [86, 110] },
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
