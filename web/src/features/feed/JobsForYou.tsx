import { ChevronDown, Search, UserRound } from 'lucide-react';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button, ButtonLink, Card, ErrorAlert, TextLink } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { useJobText } from '../employer-jobs/jobText';
import { JobCardSkeletons, JobResultCard } from '../jobs/JobResultCard';
import { SaveJobButton } from '../jobs/SaveJobButton';
import { ReasonList, ScoreBar } from '../matching/parts';
import { SECTION_OF } from '../seeker-profile/profileText';
import { useFeed, useSetRadius } from './api';
import { RADIUS_CHOICES, type FeedItem, type FeedPage, type Missing } from './types';

/** Where each missing part is filled in on the profile form. */
const SECTION: Record<Exclude<Missing, 'PROFILE'>, string> = {
  HOME_AREA: SECTION_OF.homeArea,
  SKILLS: SECTION_OF.skills,
  EXPECTED_WAGE: SECTION_OF.expectedWage,
  SHIFTS: SECTION_OF.shifts,
};

/** The reasons a card shows before "Why this job?" opens. */
const SHOWN_REASONS = 3;

/**
 * View: "Jobs for you" (M3-1), the signed-in job seeker's live posts ranked by the match engine, on the home page.
 * Each card shows its top reasons; "Why this job?" opens all of them. Without a profile it invites the person to
 * create one; while a new profile is matched for the first time, a note says the order uses the facts alone.
 */
export function JobsForYou() {
  const { t } = useTranslation();
  const feed = useFeed();
  const pages = feed.data?.pages ?? [];
  const first = pages[0];
  // A later page can repeat a post if the server had to rank again (after 10 minutes): show it once.
  const seen = new Set<string>();
  const items = pages
    .flatMap((page) => page.items)
    .filter((item) => !seen.has(item.job.id) && Boolean(seen.add(item.job.id)));

  return (
    <section aria-labelledby="jobs-for-you-title" className="min-w-0 space-y-4">
      <div>
        <h2 id="jobs-for-you-title" className="flex items-center gap-2 text-xl font-bold text-ink sm:text-2xl">
          {t('feed.title')}
        </h2>
        <p className="mt-1 text-sm text-muted">{t('feed.subtitle')}</p>
      </div>

      {feed.isPending ? (
        <>
          <p role="status" className="sr-only">
            {t('feed.loading')}
          </p>
          <JobCardSkeletons />
        </>
      ) : !first ? (
        <ErrorAlert error={feed.error}>
          <Button variant="secondary" onClick={() => void feed.refetch()}>{t('common.tryAgain')}</Button>
        </ErrorAlert>
      ) : !first.ready ? (
        <NoProfile />
      ) : (
        <>
          {first.origin && <RadiusChoice radiusKm={first.radiusKm} area={first.origin.area} />}
          {!first.personalised && (
            <Alert tone="info">
              <p>{t('feed.personalising')}</p>
            </Alert>
          )}
          <Tips page={first} />
          {items.length === 0 ? (
            <EmptyFeed canWiden={first.origin != null} />
          ) : (
            <ul aria-label={t('feed.list')} className="job-list">
              {items.map((item) => (
                <li key={item.job.id}>
                  <FeedCard item={item} />
                </li>
              ))}
            </ul>
          )}
          {feed.hasNextPage ? (
            <div className="flex justify-center">
              <Button variant="secondary" loading={feed.isFetchingNextPage} onClick={() => void feed.fetchNextPage()}>
                {t('common.loadMore')}
              </Button>
            </div>
          ) : (
            items.length > 0 && <p className="text-center text-sm text-muted">{t('feed.end')}</p>
          )}
          <ErrorAlert error={feed.isFetchNextPageError ? feed.error : null} />
        </>
      )}
    </section>
  );
}

/** One post: the job card, its top reasons, and "Why this job?" with the score and every reason. */
function FeedCard({ item }: { item: FeedItem }) {
  const { t } = useTranslation();
  const jobText = useJobText();
  const [open, setOpen] = useState(false);
  const panelId = useId();
  const title = jobText.title(item.job);
  const label = t('feed.reasons', { title });
  return (
    <JobResultCard
      job={item.job}
      action={<SaveJobButton jobId={item.job.id} title={title} />}
      footer={
        // Above the title's link, which covers the card, so the button can be pressed.
        <div className="relative z-10 mt-3 space-y-1 border-t border-line pt-3">
          {open ? (
            <div id={panelId} className="space-y-2">
              <ScoreBar score={item.score} />
              <ReasonList reasons={item.reasons} reader="seeker" label={label} />
            </div>
          ) : (
            <ReasonList reasons={item.reasons} reader="seeker" label={label} limit={SHOWN_REASONS} />
          )}
          <button
            type="button"
            aria-expanded={open}
            aria-controls={open ? panelId : undefined}
            onClick={() => setOpen((shown) => !shown)}
            className="focus-ring -ml-1 inline-flex min-h-11 items-center gap-1 rounded px-1 text-sm font-semibold text-brand hover:underline"
          >
            <ChevronDown aria-hidden className={`size-4 transition-transform ${open ? 'rotate-180' : ''}`} />
            {open ? t('feed.hideWhy') : t('feed.why')}
          </button>
        </div>
      }
    />
  );
}

/** How far the job seeker will travel, as chips; choosing one ranks the feed again. */
function RadiusChoice({ radiusKm, area }: { radiusKm: number; area: string | null }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const setRadius = useSetRadius();
  const labelId = useId();
  const current = setRadius.isPending ? setRadius.variables : radiusKm;
  const choices = (RADIUS_CHOICES as readonly number[]).includes(radiusKm)
    ? RADIUS_CHOICES
    : [...RADIUS_CHOICES, radiusKm].sort((a, b) => a - b);
  return (
    <div className="space-y-2">
      <p id={labelId} className="text-sm font-semibold text-ink">
        {t('feed.radius.label')}
      </p>
      <div role="group" aria-labelledby={labelId} className="flex flex-wrap gap-2">
        {choices.map((km) => (
          <button
            key={km}
            type="button"
            aria-pressed={km === current}
            disabled={setRadius.isPending}
            onClick={() => {
              if (km !== radiusKm) setRadius.mutate(km);
            }}
            className={`focus-ring min-h-touch rounded-control border px-2.5 text-sm sm:px-4 font-semibold disabled:cursor-wait ${
              km === current ? 'border-brand bg-brand text-white' : 'border-line-strong bg-white text-ink hover:bg-brand-soft'
            }`}
          >
            {t('feed.radius.km', { km: formatNumber(km, language) })}
          </button>
        ))}
      </div>
      {area && <p className="text-xs text-muted">{t('jobSearch.results.fromHome', { area })}</p>}
      <ErrorAlert error={setRadius.error} />
    </div>
  );
}

/** What to add to the profile for better matches, and the posts left out for a missing licence or certificate. */
function Tips({ page }: { page: FeedPage }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const missing = page.missing.filter((part): part is Exclude<Missing, 'PROFILE'> => part !== 'PROFILE');
  return (
    <>
      {missing.length > 0 && (
        <Alert tone="info">
          <p className="font-semibold">{t('feed.missing.title')}</p>
          <ul className="flex flex-wrap gap-x-4">
            {missing.map((part) => (
              <li key={part}>
                <TextLink to={`/seeker/profile/edit#${SECTION[part]}`} className="inline-flex min-h-11 items-center">
                  {t(`feed.missing.${part}`)}
                </TextLink>
              </li>
            ))}
          </ul>
        </Alert>
      )}
      {page.needDocuments > 0 && (
        <Alert tone="info">
          <p>
            {t('feed.needDocuments', { count: page.needDocuments, number: formatNumber(page.needDocuments, language) })}
          </p>
          <TextLink to="/seeker/documents" className="inline-flex min-h-11 items-center">
            {t('feed.addDocument')}
          </TextLink>
        </Alert>
      )}
    </>
  );
}

function NoProfile() {
  const { t } = useTranslation();
  return (
    <Card className="text-center">
      <UserRound aria-hidden className="mx-auto size-9 text-brand" />
      <h3 className="mt-3 text-lg font-bold text-ink">{t('feed.noProfile.title')}</h3>
      <p className="mt-1 text-muted">{t('feed.noProfile.text')}</p>
      <ButtonLink to="/seeker/profile/edit" className="mt-5">
        {t('feed.noProfile.button')}
      </ButtonLink>
    </Card>
  );
}

function EmptyFeed({ canWiden }: { canWiden: boolean }) {
  const { t } = useTranslation();
  return (
    <Card className="text-center">
      <Search aria-hidden className="mx-auto size-9 text-brand" />
      <h3 className="mt-3 text-lg font-bold text-ink">{t('feed.empty.title')}</h3>
      <p className="mt-1 text-muted">{canWiden ? t('feed.empty.text') : t('feed.empty.later')}</p>
      <ButtonLink to="/jobs" variant="secondary" className="mt-5">
        {t('feed.empty.search')}
      </ButtonLink>
    </Card>
  );
}
