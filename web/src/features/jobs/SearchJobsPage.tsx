import { Keyboard, ListFilter, MapPin, MessagesSquare, SearchX, X } from 'lucide-react';
import { useEffect, useMemo, useRef, useState, type RefObject } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router';
import { Button, Card, Container, ErrorAlert, PageBanner } from '../../components/ui';
import { ApiError } from '../../lib/api';
import { usePageTitle } from '../../lib/usePageTitle';
import { useCurrentUser } from '../auth/api';
import { useJobText } from '../employer-jobs/jobText';
import { useOccupationName } from '../seeker-profile/api';
import { useHomeArea, useJobSearch } from './api';
import { ConversationSearch } from './ConversationSearch';
import { FilterSheet } from './FilterSheet';
import {
  countFilters,
  readFilters,
  toSearchParams,
  widerRadius,
  withoutFilters,
  type JobFilters,
} from './filters';
import { JobCardSkeletons, JobResultCard } from './JobResultCard';
import { JobSearchForm } from './JobSearchForm';
import { SaveJobButton } from './SaveJobButton';
import { useSearchText } from './searchText';
import { SEARCH_SORTS, type HomeArea, type SearchSort } from './types';

/**
 * View: job search (/jobs), open to everyone. A search box (Bangla, Banglish or English), the filter sheet, the order
 * and the number of results; 20 results at a time, more as the list scrolls ("Show more" too). The search and its
 * filters are the page's URL, so a search can be shared and the back button goes to the search before.
 */
export function SearchJobsPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const filters = useMemo(() => readFilters(params), [params]);
  usePageTitle(filters.q ? t('jobSearch.titleFor', { q: filters.q }) : t('jobSearch.title'));
  const { user } = useCurrentUser();
  const home = useHomeArea();
  const search = useJobSearch(filters);
  const searchText = useSearchText();
  const jobText = useJobText();
  const chips = useFilterChips(filters, home);
  const [sheet, setSheet] = useState<'filters' | 'map' | null>(null);
  const [conversing, setConversing] = useState(false);
  const more = useRef<HTMLDivElement>(null);

  const pages = search.data?.pages ?? [];
  const items = pages.flatMap((page) => page.items);
  const total = pages[0]?.total ?? null;
  const origin = pages[0]?.origin ?? null;
  const canMeasure = Boolean(filters.point || home || origin);
  const inUse = countFilters(filters);
  const needsPlace = search.error instanceof ApiError && search.error.code === 'search.location.needed';

  useWhenVisible(more, search.hasNextPage && !search.isFetching && !search.isFetchNextPageError, () => {
    void search.fetchNextPage();
  });

  function apply(next: JobFilters) {
    setParams(toSearchParams(next));
  }

  return (
    <>
      <PageBanner title={t('jobSearch.title')} subtitle={t(conversing ? 'conversation.subtitle' : 'jobSearch.subtitle')}>
        {conversing ? (
          <ConversationSearch
            key={params.toString()}
            filters={filters}
            isSeeker={user?.role === 'SEEKER'}
            home={home}
            onApply={apply}
          />
        ) : (
          <JobSearchForm value={filters.q} onSearch={(q) => apply({ ...filters, q })} />
        )}
        <Button variant="ghost" className="mt-1 px-1" onClick={() => setConversing(!conversing)}>
          {conversing ? <Keyboard aria-hidden className="size-4" /> : <MessagesSquare aria-hidden className="size-4" />}
          {t(conversing ? 'conversation.keyword' : 'conversation.open')}
        </Button>
      </PageBanner>

      <Container className="space-y-3 py-4 sm:py-6">
        <div className="flex flex-wrap items-center gap-3">
          <Button
            variant="secondary"
            aria-haspopup="dialog"
            aria-label={
              inUse > 0
                ? `${t('jobSearch.filters.button')} ${t('jobSearch.filters.inUse', { count: inUse, number: searchText.number(inUse) })}`
                : undefined
            }
            onClick={() => setSheet('filters')}
          >
            <ListFilter aria-hidden className="size-4" />
            {t('jobSearch.filters.button')}
            {inUse > 0 && (
              <span aria-hidden className="rounded-full bg-brand px-2 text-xs leading-5 text-white">
                {searchText.number(inUse)}
              </span>
            )}
          </Button>
          <div className="ml-auto flex min-w-0 items-center gap-2">
            <label htmlFor="job-search-sort" className="text-sm text-muted max-sm:sr-only">
              {t('jobSearch.sort.label')}
            </label>
            <select
              id="job-search-sort"
              value={filters.sort}
              onChange={(event) => apply({ ...filters, sort: event.target.value as SearchSort })}
              className="focus-ring min-h-11 max-w-[52vw] rounded-lg border border-field bg-white px-2 text-sm font-semibold text-ink"
            >
              {SEARCH_SORTS.map((sort) => {
                const unavailable = sort === 'NEAREST' && !canMeasure;
                return (
                  <option key={sort} value={sort} disabled={unavailable && filters.sort !== sort}>
                    {t(unavailable ? 'jobSearch.sort.needsPlace' : `jobSearch.sort.${sort}`)}
                  </option>
                );
              })}
            </select>
          </div>
        </div>

        {chips.length > 0 && (
          <ul aria-label={t('jobSearch.filters.active')} className="flex flex-wrap items-center gap-2">
            {chips.map((chip) => (
              <li key={chip.key} className="max-w-full [overflow-wrap:anywhere]">
                <button
                  type="button"
                  onClick={() => apply(chip.without)}
                  aria-label={t('jobSearch.filters.remove', { name: chip.label })}
                  className="focus-ring inline-flex min-h-11 items-center gap-1.5 rounded-full border border-brand/30 bg-brand-soft px-3 text-sm font-semibold text-brand hover:bg-white"
                >
                  {chip.label}
                  <X aria-hidden className="size-4" />
                </button>
              </li>
            ))}
            {chips.length > 1 && (
              <li>
                <Button variant="ghost" className="px-3" onClick={() => apply(withoutFilters(filters))}>
                  {t('jobSearch.empty.clearAll')}
                </Button>
              </li>
            )}
          </ul>
        )}

        <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1">
          <p role="status" className="font-semibold text-ink">
            {search.isPending
              ? t('jobSearch.results.loading')
              : search.isSuccess && total != null
                ? t('jobSearch.results.count', { count: total, number: searchText.number(total) })
                : ''}
          </p>
          <Button variant="ghost" aria-haspopup="dialog" onClick={() => setSheet('map')} className="px-2">
            <MapPin aria-hidden className="size-4" />{t('map.choose')}
          </Button>
        </div>
        {search.isSuccess && origin && (
          <p className="flex items-center gap-1.5 text-sm text-muted">
            <MapPin aria-hidden className="size-4 shrink-0 text-brand" />
            {origin.source === 'HOME'
              ? t('jobSearch.results.fromHome', { area: origin.area ?? '' })
              : t('jobSearch.results.fromMap')}
          </p>
        )}

        {search.isPending && <JobCardSkeletons />}
        {search.isError && !search.isFetchNextPageError && (
          <ErrorAlert error={search.error}>
            {!needsPlace && <Button variant="secondary" onClick={() => void search.refetch()}>{t('common.tryAgain')}</Button>}
            {needsPlace && (
              <Button variant="secondary" onClick={() => setSheet('filters')}>
                {t('jobSearch.filters.choosePlace')}
              </Button>
            )}
          </ErrorAlert>
        )}
        {search.isSuccess && items.length === 0 && <NoResults filters={filters} chips={chips} onApply={apply} />}

        {items.length > 0 && (
          <ul aria-label={t('jobSearch.results.label')} className="job-list">
            {items.map((job) => (
              <li key={job.id}>
                <JobResultCard
                  job={job}
                  action={user?.role === 'SEEKER' && <SaveJobButton jobId={job.id} title={jobText.title(job)} />}
                />
              </li>
            ))}
          </ul>
        )}

        <div ref={more} />
        {search.isFetchNextPageError && <ErrorAlert error={search.error} />}
        {search.hasNextPage && (
          <Button
            variant="ghost"
            className="w-full"
            loading={search.isFetchingNextPage}
            onClick={() => void search.fetchNextPage()}
          >
            {t('common.loadMore')}
          </Button>
        )}
        {search.isSuccess && !search.hasNextPage && items.length > 0 && (
          <p className="text-center text-sm text-muted">{t('jobSearch.results.end')}</p>
        )}
      </Container>

      {sheet && (
        <FilterSheet
          startOnMap={sheet === 'map'}
          filters={filters}
          home={home}
          isSeeker={user?.role === 'SEEKER'}
          onClose={() => setSheet(null)}
          onApply={(next) => {
            setSheet(null);
            apply(next);
          }}
        />
      )}
    </>
  );
}

type Chip = { key: 'occupation' | 'area' | 'radius' | 'point' | 'wage' | 'type' | 'shift'; label: string; without: JobFilters };

/** The filters in use, each with the search it leaves when removed. */
function useFilterChips(filters: JobFilters, home: HomeArea | null): Chip[] {
  const { t } = useTranslation();
  const occupationName = useOccupationName();
  const searchText = useSearchText();
  const chips: Chip[] = [];
  if (filters.occupation) {
    chips.push({ key: 'occupation', label: occupationName(filters.occupation), without: { ...filters, occupation: null } });
  }
  if (filters.area) {
    chips.push({ key: 'area', label: filters.area, without: { ...filters, area: '' } });
  }
  if (filters.radiusKm != null) {
    chips.push({ key: 'radius', label: searchText.within(filters.radiusKm), without: { ...filters, radiusKm: null } });
  }
  if (filters.point) {
    // Without the map's place, a job seeker measures from home; anyone else can't limit or sort by distance.
    const without: JobFilters = home
      ? { ...filters, point: null }
      : { ...filters, point: null, radiusKm: null, sort: filters.sort === 'NEAREST' ? 'NEWEST' : filters.sort };
    chips.push({ key: 'point', label: t('jobSearch.filters.fromPlace'), without });
  }
  if (filters.wageMin != null) {
    const pay = searchText.lowestPay(filters.wageMin, filters.wagePeriod);
    chips.push({
      key: 'wage',
      label: filters.guaranteed ? t('conversation.minimum', { pay }) : pay,
      without: { ...filters, wageMin: null, wagePeriod: 'MONTHLY', guaranteed: false },
    });
  }
  if (filters.jobType) {
    chips.push({ key: 'type', label: t(`seekerProfile.jobTypes.${filters.jobType}`), without: { ...filters, jobType: null } });
  }
  if (filters.shift) {
    chips.push({
      key: 'shift',
      label: t('jobSearch.filters.shiftChip', { shift: t(`seekerProfile.shiftNames.${filters.shift}`) }),
      without: { ...filters, shift: null },
    });
  }
  return chips;
}

/** Nothing found: what to change, from the filters in use ("look farther", "any pay", "without the night shift"). */
function NoResults({ filters, chips, onApply }: { filters: JobFilters; chips: Chip[]; onApply: (next: JobFilters) => void }) {
  const { t } = useTranslation();
  const searchText = useSearchText();
  // A place on the map alone only measures distances: nothing was left out.
  if (!filters.q && chips.every((chip) => chip.key === 'point')) {
    return (
      <Card className="flex flex-col items-center gap-3 py-12 text-center text-muted">
        <SearchX aria-hidden className="size-10" />
        <p>{t('jobSearch.empty.noJobs')}</p>
      </Card>
    );
  }
  const wider = filters.radiusKm != null ? widerRadius(filters.radiusKm) : null;
  return (
    <Card className="flex flex-col items-center gap-3 py-10 text-center">
      <SearchX aria-hidden className="size-10 text-muted" />
      <h2 className="text-lg font-bold text-ink">{t('jobSearch.empty.title')}</h2>
      <p className="text-muted">{t('jobSearch.empty.try')}</p>
      <ul className="flex w-full max-w-sm flex-col gap-2">
        {chips.map((chip) => {
          if (chip.key === 'point') return null;
          const label =
            chip.key === 'radius'
              ? wider
                ? t('jobSearch.empty.wider', { km: searchText.number(wider) })
                : t('jobSearch.empty.anyDistance')
              : chip.key === 'wage'
                ? t('jobSearch.empty.anyPay')
                : t('jobSearch.empty.without', { name: chip.label });
          const next = chip.key === 'radius' ? { ...filters, radiusKm: wider } : chip.without;
          return (
            <li key={chip.key}>
              <Button variant="secondary" className="w-full" onClick={() => onApply(next)}>
                {label}
              </Button>
            </li>
          );
        })}
        {filters.q && (
          <li>
            <Button variant="secondary" className="w-full" onClick={() => onApply({ ...filters, q: '' })}>
              {t('jobSearch.empty.without', { name: filters.q })}
            </Button>
          </li>
        )}
        {chips.length > 1 && (
          <li>
            <Button variant="ghost" className="w-full" onClick={() => onApply(withoutFilters(filters))}>
              {t('jobSearch.empty.clearAll')}
            </Button>
          </li>
        )}
      </ul>
      {filters.q && <p className="max-w-md text-sm text-muted">{t('jobSearch.empty.spelling')}</p>}
    </Card>
  );
}

/** Calls `callback` when the element scrolls into view (a little before), while `enabled`. Without
 *  IntersectionObserver (old browsers, tests) nothing happens: the "Show more" button still works. */
function useWhenVisible(ref: RefObject<HTMLElement | null>, enabled: boolean, callback: () => void) {
  const latest = useRef(callback);
  useEffect(() => {
    latest.current = callback;
  });
  useEffect(() => {
    const element = ref.current;
    if (!enabled || !element || typeof IntersectionObserver === 'undefined') return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) latest.current();
      },
      { rootMargin: '0px 0px 600px 0px' },
    );
    observer.observe(element);
    return () => observer.disconnect();
  }, [ref, enabled]);
}
