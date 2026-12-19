import { X } from 'lucide-react';
import { lazy, Suspense, useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, SelectField, TextField, TextLink } from '../../components/ui';
import { toAsciiDigits } from '../../lib/format';
import { useOccupations } from '../seeker-profile/api';
import { JOB_TYPES, SHIFTS, WAGE_PERIODS, type WagePeriod } from '../seeker-profile/types';
import { MAX_WAGE, RADIUS_STEPS, radiusAt, radiusIndex, withoutFilters, type JobFilters } from './filters';
import { useSearchText } from './searchText';
import type { HomeArea } from './types';

// Leaflet is big: it loads only when someone measures from a place on the map.
const MapPicker = lazy(() => import('../../components/MapPicker').then((module) => ({ default: module.MapPicker })));

type From = 'HOME' | 'MAP';

type FilterSheetProps = {
  filters: JobFilters;
  startOnMap?: boolean;
  /** The job seeker's home area with its pin; null for guests and job seekers without one. */
  home: HomeArea | null;
  /** A signed-in job seeker, who can pin their home area on their profile. */
  isSeeker: boolean;
  onApply: (filters: JobFilters) => void;
  onClose: () => void;
};

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex="0"]';

/**
 * View: the search filters, in a sheet that slides up from the bottom on phones and in from the side on wider screens:
 * category, distance (from the home area or a place on the map, with a slider), lowest pay with its period, job type
 * and shift. Changes apply with "Show results"; closing the sheet (×, Escape, a tap outside) drops them.
 * Mount it only while it is open: it starts from `filters` each time.
 */
export function FilterSheet({ filters, startOnMap, home, isSeeker, onApply, onClose }: FilterSheetProps) {
  const { t, i18n } = useTranslation();
  const english = i18n.resolvedLanguage === 'en';
  const searchText = useSearchText();
  const occupations = useOccupations();
  const titleId = useId();
  const sliderId = useId();
  const placeHintId = useId();
  const panel = useRef<HTMLDivElement>(null);
  const distance = useRef<HTMLFieldSetElement>(null);
  const [draft, setDraft] = useState<JobFilters>(filters);
  const [from, setFrom] = useState<From>(startOnMap || filters.point || !home ? 'MAP' : 'HOME');
  const [wageText, setWageText] = useState(filters.wageMin != null ? searchText.number(filters.wageMin, { useGrouping: false }) : '');
  const [wageError, setWageError] = useState<string | null>(null);
  const [placeError, setPlaceError] = useState<string | null>(null);

  const set = (change: Partial<JobFilters>) => setDraft((current) => ({ ...current, ...change }));
  const hasOrigin = from === 'HOME' ? home != null : draft.point != null;
  const radiusText = draft.radiusKm != null ? searchText.within(draft.radiusKm) : t('jobSearch.filters.anyDistance');
  const knownOccupation = !draft.occupation || occupations.data?.some((item) => item.code === draft.occupation);

  const close = useRef(onClose);
  useEffect(() => {
    close.current = onClose;
  });

  // While open: the page behind doesn't scroll, focus starts in the sheet and goes back to the opener afterwards.
  // Escape closes; Tab and Shift+Tab stay inside the sheet.
  useEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    if (startOnMap) distance.current?.focus();
    else panel.current?.focus();

    function onKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        close.current();
        return;
      }
      if (event.key !== 'Tab' || !panel.current) return;
      const focusable = [...panel.current.querySelectorAll<HTMLElement>(FOCUSABLE)];
      if (focusable.length === 0) return;
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      const active = document.activeElement;
      if (event.shiftKey && (active === first || active === panel.current)) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && (active === last || !panel.current.contains(active))) {
        event.preventDefault();
        first.focus();
      }
    }
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.body.style.overflow = overflow;
      opener?.focus();
    };
  }, [startOnMap]);

  function clearAll() {
    setDraft(withoutFilters(draft));
    setFrom(home ? 'HOME' : 'MAP');
    setWageText('');
    setWageError(null);
    setPlaceError(null);
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    const typed = toAsciiDigits(wageText).replace(/[\s,]/g, '');
    const wage = typed === '' ? null : /^\d{1,8}$/.test(typed) ? Number(typed) : NaN;
    const wageOk = wage == null || (Number.isInteger(wage) && wage >= 1 && wage <= MAX_WAGE);
    const point = from === 'MAP' ? draft.point : null;
    const origin = point != null || (from === 'HOME' && home != null);
    const placeOk = draft.radiusKm == null || origin;
    setWageError(wageOk ? null : t('validation.amount'));
    setPlaceError(placeOk ? null : t('jobSearch.filters.pickPlace'));
    if (!wageOk || !placeOk) return;
    onApply({
      ...draft,
      point,
      wageMin: wage,
      guaranteed: wage != null && draft.guaranteed,
      // Nearest first needs a place to measure from.
      sort: draft.sort === 'NEAREST' && !origin ? 'NEWEST' : draft.sort,
    });
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-stretch sm:justify-end">
      <div aria-hidden className="absolute inset-0 bg-ink/50 motion-safe:animate-fade-in" onClick={onClose} />
      <div
        ref={panel}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        className="relative flex max-h-[92dvh] w-full flex-col rounded-t-2xl bg-white shadow-xl outline-none motion-safe:animate-sheet-up sm:max-h-none sm:w-[30rem] sm:rounded-none sm:rounded-l-2xl sm:motion-safe:animate-sheet-in"
      >
        <div aria-hidden className="mx-auto mt-2 h-1.5 w-12 shrink-0 rounded-full bg-line-strong sm:hidden" />
        <div className="flex items-center justify-between gap-3 border-b border-line px-5 py-3">
          <h2 id={titleId} className="text-lg font-bold text-ink">
            {t('jobSearch.filters.title')}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label={t('jobSearch.filters.close')}
            className="focus-ring grid size-11 place-items-center rounded-lg text-muted hover:bg-page hover:text-ink"
          >
            <X aria-hidden className="size-5" />
          </button>
        </div>

        <form onSubmit={submit} noValidate className="flex min-h-0 flex-1 flex-col">
          <div className="flex-1 space-y-6 overflow-y-auto overscroll-contain px-5 py-4">
            <SelectField
              label={t('jobSearch.filters.category')}
              value={draft.occupation ?? ''}
              onChange={(event) => set({ occupation: event.target.value || null })}
            >
              <option value="">{t('jobSearch.filters.anyCategory')}</option>
              {!knownOccupation && draft.occupation && <option value={draft.occupation}>{draft.occupation}</option>}
              {occupations.data?.map((occupation) => (
                <option key={occupation.code} value={occupation.code}>
                  {english ? occupation.en : occupation.bn}
                </option>
              ))}
            </SelectField>

            <TextField
              label={t('conversation.area')}
              maxLength={120}
              value={draft.area}
              onChange={(event) => set({ area: event.target.value })}
            />

            <fieldset ref={distance} tabIndex={-1} className="space-y-3 focus:outline-none">
              <legend className="text-sm font-semibold text-ink">{t('jobSearch.filters.distance')}</legend>
              {home && (
                <ChoiceGroup
                  legend={t('jobSearch.filters.from')}
                  value={from}
                  options={[
                    { value: 'HOME', label: t('jobSearch.filters.fromHome', { area: home.area }) },
                    { value: 'MAP', label: t('jobSearch.filters.fromMap') },
                  ]}
                  onChange={(value) => {
                    setFrom(value ?? 'HOME');
                    setPlaceError(null);
                  }}
                  small
                />
              )}
              {!home && isSeeker && (
                <p className="text-sm text-muted">
                  {t('jobSearch.filters.noHome')}{' '}
                  <TextLink to="/seeker/profile/edit">{t('jobSearch.filters.editProfile')}</TextLink>
                </p>
              )}
              {from === 'MAP' && (
                <Suspense fallback={<div className="h-[240px] motion-safe:animate-pulse rounded-xl bg-page" />}>
                  <MapPicker
                    value={draft.point}
                    onChange={(point) => {
                      set({ point, radiusKm: point ? draft.radiusKm : null });
                      setPlaceError(null);
                    }}
                    height={240}
                  />
                </Suspense>
              )}
              <div>
                <div className="flex items-center justify-between gap-3">
                  <label htmlFor={sliderId} className="text-sm text-ink">
                    {t('jobSearch.filters.howFar')}
                  </label>
                  <span className="text-sm font-semibold text-brand">{radiusText}</span>
                </div>
                <input
                  id={sliderId}
                  type="range"
                  min={0}
                  max={RADIUS_STEPS.length}
                  step={1}
                  value={radiusIndex(draft.radiusKm)}
                  onChange={(event) => set({ radiusKm: radiusAt(Number(event.target.value)) })}
                  aria-valuetext={radiusText}
                  aria-describedby={hasOrigin ? undefined : placeHintId}
                  disabled={!hasOrigin}
                  className="focus-ring mt-2 block h-11 w-full cursor-pointer accent-brand disabled:cursor-not-allowed disabled:opacity-50"
                />
                <div aria-hidden className="flex justify-between text-xs text-muted">
                  <span>{searchText.within(RADIUS_STEPS[0])}</span>
                  <span>{t('jobSearch.filters.anyDistance')}</span>
                </div>
                {!hasOrigin && (
                  <p id={placeHintId} className="mt-1.5 text-sm text-muted">
                    {t('jobSearch.filters.needPlace')}
                  </p>
                )}
                {placeError && (
                  <p role="alert" className="mt-1.5 text-sm font-medium text-danger">
                    {placeError}
                  </p>
                )}
              </div>
            </fieldset>

            <fieldset>
              <legend className="text-sm font-semibold text-ink">{t('jobSearch.filters.pay')}</legend>
              <div className="mt-2 grid grid-cols-[minmax(0,1fr)_9rem] items-start gap-3">
                <TextField
                  label={t('jobSearch.filters.payAmount')}
                  inputMode="numeric"
                  autoComplete="off"
                  value={wageText}
                  onChange={(event) => setWageText(event.target.value)}
                  error={wageError ?? undefined}
                  placeholder={searchText.number(15000, { useGrouping: false })}
                />
                <SelectField
                  label={t('jobSearch.filters.payPeriod')}
                  value={draft.wagePeriod}
                  onChange={(event) => set({ wagePeriod: event.target.value as WagePeriod })}
                >
                  {WAGE_PERIODS.map((period) => (
                    <option key={period} value={period}>
                      {t(`seekerProfile.wage.periods.${period}`)}
                    </option>
                  ))}
                </SelectField>
              </div>
              <label className="mt-2 flex min-h-11 cursor-pointer items-center gap-2 text-sm font-semibold text-ink">
                <input
                  type="checkbox"
                  className="size-5 shrink-0 accent-brand"
                  checked={draft.guaranteed}
                  onChange={(event) => set({ guaranteed: event.target.checked })}
                />
                {t('conversation.guarantee')}
              </label>
              <p className="text-sm text-muted">{t(draft.guaranteed ? 'conversation.guaranteeHint' : 'jobSearch.filters.payHint')}</p>
            </fieldset>

            <ChoiceGroup
              legend={t('jobSearch.filters.jobType')}
              value={draft.jobType}
              options={[
                { value: null, label: t('jobSearch.filters.any') },
                ...JOB_TYPES.map((type) => ({ value: type, label: t(`seekerProfile.jobTypes.${type}`) })),
              ]}
              onChange={(jobType) => set({ jobType })}
            />

            <ChoiceGroup
              legend={t('jobSearch.filters.shift')}
              hint={t('jobSearch.filters.shiftHint')}
              value={draft.shift}
              options={[
                { value: null, label: t('jobSearch.filters.any') },
                ...SHIFTS.map((shift) => ({ value: shift, label: t(`seekerProfile.shiftNames.${shift}`) })),
              ]}
              onChange={(shift) => set({ shift })}
            />
          </div>

          <div className="flex gap-3 border-t border-line px-5 py-3">
            <Button variant="ghost" onClick={clearAll}>
              {t('jobSearch.filters.clear')}
            </Button>
            <Button type="submit" className="flex-1">
              {t('jobSearch.filters.apply')}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}

type Choice<T extends string> = { value: T | null; label: string };

/** One choice from a few, as a row of chips (radio buttons underneath, so arrows and screen readers work). */
function ChoiceGroup<T extends string>({
  legend,
  hint,
  value,
  options,
  onChange,
  small = false,
}: {
  legend: string;
  hint?: string;
  value: T | null;
  options: Choice<T>[];
  onChange: (value: T | null) => void;
  small?: boolean;
}) {
  const name = useId();
  const hintId = useId();
  return (
    <fieldset aria-describedby={hint ? hintId : undefined}>
      <legend className={small ? 'text-sm text-ink' : 'text-sm font-semibold text-ink'}>{legend}</legend>
      <div className="mt-2 flex flex-wrap gap-2">
        {options.map((option) => (
          <label
            key={option.value ?? 'any'}
            className="inline-flex min-h-11 cursor-pointer items-center rounded-full border border-line-strong bg-white px-4 text-sm font-semibold text-ink transition-colors hover:bg-brand-soft has-checked:border-brand has-checked:bg-brand-soft has-checked:text-brand has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-brand"
          >
            <input
              type="radio"
              name={name}
              className="sr-only"
              checked={value === option.value}
              onChange={() => onChange(option.value)}
            />
            {option.label}
          </label>
        ))}
      </div>
      {hint && (
        <p id={hintId} className="mt-1.5 text-sm text-muted">
          {hint}
        </p>
      )}
    </fieldset>
  );
}
