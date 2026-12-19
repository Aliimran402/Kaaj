import { NO_FILTERS, type JobFilters } from './filters';

type Editable = 'occupation' | 'area' | 'wageMin' | 'radiusKm' | 'jobType' | 'shift';
export type SearchChange = {
  [K in Editable | 'wagePeriod']: JobFilters[K] | null;
} & {
  guaranteed: boolean;
  reset: boolean;
  clear: Editable[];
  askArea: boolean;
  aiUsed: boolean;
};

export type PendingSearch = {
  next: JobFilters;
  askArea: boolean;
  askPeriod: boolean;
};

/** Keep the URL untouched until each missing detail has been confirmed. */
export function editSearch(filters: JobFilters, edit: SearchChange): PendingSearch | null {
  const base = edit.reset ? NO_FILTERS : filters;
  const next = { ...base };
  for (const key of edit.clear) {
    if (key === 'area') next.area = '';
    else next[key] = null;
    if (key === 'wageMin') {
      next.guaranteed = false;
      next.wagePeriod = 'MONTHLY';
    }
  }
  let understood = edit.reset || edit.clear.length > 0 || edit.askArea;
  for (const key of ['occupation', 'area', 'radiusKm', 'wageMin', 'shift', 'jobType'] as const) {
    if (edit[key] != null && !edit.clear.includes(key)) {
      Object.assign(next, { [key]: edit[key] });
      understood = true;
    }
  }
  if (next.wageMin != null) {
    if (edit.wagePeriod) next.wagePeriod = edit.wagePeriod;
    if (edit.guaranteed) next.guaranteed = true;
    understood ||= Boolean(edit.wagePeriod || edit.guaranteed);
  }
  if (!understood) return null;
  if (next.area && next.area !== base.area) next.point = null;
  return {
    next,
    askArea: edit.askArea,
    askPeriod: next.wageMin != null && base.wageMin == null && !edit.wagePeriod,
  };
}
