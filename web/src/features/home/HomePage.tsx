import {
  ArrowRight,
  BadgeCheck,
  Building,
  BriefcaseBusiness,
  CircleCheck,
  ChevronRight,
  ListOrdered,
  Search,
  UserRound,
  UsersRound,
} from 'lucide-react';
import { lazy, Suspense } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useSearchParams } from 'react-router';
import { SlideArrow } from '../../components/SlideArrow';
import { Badge, Button, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { useCardSlider } from '../../components/useCardSlider';
import { formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useCurrentUser, type Me, type Role } from '../auth/api';
import { useJobSearch } from '../jobs/api';
import { NO_FILTERS, readFilters, toSearchParams } from '../jobs/filters';
import { JobCardSkeletons, JobResultCard } from '../jobs/JobResultCard';
import { LatestReviews } from '../reviews/LatestReviews';
import { JOB_TYPES, type JobType } from '../seeker-profile/types';
import { HomeBanner } from './HomeBanner';

// "Jobs for you" (M3-1) loads only for job seekers, so the first page stays small for everyone else.
const JobsForYou = lazy(() => import('../feed/JobsForYou').then((module) => ({ default: module.JobsForYou })));

const ReviewSummary = lazy(() => import('./WorkSummary').then((module) => ({ default: module.ReviewSummary })));
const RecentPosts = lazy(() => import('./WorkSummary').then((module) => ({ default: module.RecentPosts })));

export function HomePage() {
  const { t } = useTranslation();
  usePageTitle(t('home.title'));
  const { user, isLoading, isError } = useCurrentUser();
  if (isLoading) return <Spinner />;
  return user ? <SignedInHome user={user} /> : <GuestHome offline={isError} />;
}

function GuestHome({ offline }: { offline: boolean }) {
  return (
    <>
      <HomeBanner />
      {!offline && <LatestJobs />}
      {!offline && <LatestReviews />}
      <HowItWorks showSignUp />
    </>
  );
}

/** Share the filter and query cache with /jobs so Back restores the preview. */
function LatestJobs() {
  const { t, i18n } = useTranslation();
  const [params, setParams] = useSearchParams();
  const { jobType } = readFilters(params);
  const filters = { ...NO_FILTERS, jobType };
  const search = useJobSearch(filters);
  const jobs = search.data?.pages[0]?.items ?? [];
  const { track, move, first, end, canScroll } = useCardSlider(jobs.length, jobType);
  const total = search.data?.pages[0]?.total ?? jobs.length;
  const number = (n: number) => formatNumber(n, i18n.resolvedLanguage ?? 'bn');

  function selectType(type: JobType | null) {
    setParams(toSearchParams({ ...NO_FILTERS, jobType: type }), { preventScrollReset: true, replace: true });
  }

  return (
    <Container className="pt-4 pb-7 sm:pt-7 sm:pb-10">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-x-1 gap-y-1 sm:gap-x-6 lg:mb-4 lg:justify-start lg:gap-x-8">
        <h2 id="latest-jobs" tabIndex={-1} className="scroll-mt-3 font-display text-xl font-bold sm:text-2xl lg:text-[1.75rem]">{t('home.hero.latest')}</h2>
        <div
          role="group"
          aria-label={t('jobSearch.filters.jobType')}
          className="flex flex-wrap justify-between gap-x-1 max-lg:order-last max-lg:basis-full sm:justify-start sm:gap-x-5"
        >
          {[null, ...JOB_TYPES].map((type) => (
            <button
              key={type ?? 'all'}
              type="button"
              aria-pressed={type === jobType}
              onClick={() => selectType(type)}
              className="focus-ring min-h-touch min-w-touch border-b-2 border-transparent text-xs font-semibold text-muted hover:text-brand aria-pressed:border-brand aria-pressed:text-brand motion-safe:transition-colors min-[22rem]:px-1 sm:px-2 sm:text-sm"
            >
              {type ? t(`seekerProfile.jobTypes.${type}`) : t('home.hero.allTypes')}
            </button>
          ))}
        </div>
        <div className="ml-auto flex items-center gap-2 sm:gap-5">
          <Link
            to={{ pathname: '/jobs', search: toSearchParams(filters).toString() }}
            className="focus-ring inline-flex min-h-touch items-center gap-2 rounded text-sm font-bold text-brand underline-offset-4 hover:underline"
          >
            {t(jobType ? 'home.hero.viewResults' : 'home.hero.all')}
            <ArrowRight aria-hidden className="hidden size-[1.125rem] sm:block" />
          </Link>
          {canScroll && jobs.length > 1 && (
            <div role="group" aria-label={t('home.hero.latest')} className="flex gap-1 sm:gap-2">
              <SlideArrow previous label={t('home.slider.previousJob')} disabled={first === 0} move={move} />
              <SlideArrow label={t('home.slider.nextJob')} disabled={end === jobs.length} move={move} />
              <span aria-live="polite" className="sr-only">
                {t('home.slider.visibleJobs', { start: number(first + 1), end: number(end), total: number(jobs.length) })}
              </span>
            </div>
          )}
        </div>
      </div>
      <p role="status" className="sr-only">
        {search.isPending ? t('jobSearch.results.loading') : search.isSuccess && t('jobSearch.results.count', {
          count: total, number: number(total),
        })}
      </p>
      {search.isPending && <JobCardSkeletons />}
      {search.isError && (
        <ErrorAlert error={search.error}>
          <Button variant="secondary" onClick={() => void search.refetch()}>{t('common.tryAgain')}</Button>
        </ErrorAlert>
      )}
      {search.isSuccess && (jobs.length ? (
        <ul ref={track} className="card-slider jobs-slider" aria-label={t('home.hero.latest')}>
          {jobs.map((job) => (
            <li key={job.id} className="min-w-0 snap-start rounded-panel border border-line bg-white transition-colors hover:border-brand focus-within:border-brand">
              <JobResultCard job={job} inSlider />
            </li>
          ))}
        </ul>
      ) : jobType ? (
        <div className="surface flex flex-wrap items-center justify-between gap-3">
          <p className="text-muted">{t('jobSearch.empty.title')}</p>
          <Button variant="secondary" onClick={() => selectType(null)}>{t('home.hero.all')}</Button>
        </div>
      ) : (
        <div className="flex flex-wrap items-center justify-between gap-4 border-y border-line py-6">
          <p className="max-w-lg text-muted">{t('home.hero.waiting')}</p>
          <ButtonLink to="/register?role=SEEKER">{t('home.hero.primary')}</ButtonLink>
        </div>
      ))}
    </Container>
  );
}

const NEXT_STEPS = {
  SEEKER: [
    { text: 'home.next.SEEKER.one', label: 'nav.myProfile', icon: UserRound, to: '/seeker/profile' },
    { text: 'home.next.SEEKER.two', label: 'nav.myDocuments', icon: BadgeCheck, to: '/seeker/documents' },
    { text: 'home.next.SEEKER.three', label: 'nav.findJobs', icon: Search, to: '/jobs' },
  ],
  EMPLOYER: [
    { text: 'home.next.EMPLOYER.one', label: 'nav.businessProfile', icon: Building, to: '/employer/profile' },
    { text: 'home.next.EMPLOYER.two', label: 'employerJobs.list.post', icon: BriefcaseBusiness, to: '/employer/jobs/new' },
    // M3-2: each post's applicants, ranked by fit, open from "My jobs"
    { text: 'home.next.EMPLOYER.three', label: 'nav.myJobs', icon: ListOrdered, to: '/employer/jobs' },
  ],
  ADMIN: [
    { text: 'home.next.ADMIN.four', label: 'nav.users', icon: UsersRound, to: '/admin/users' },
  ],
} as const satisfies Record<Role, readonly { text: string; label: string; icon: typeof Search; to: string }[]>;

function SignedInHome({ user }: { user: Me }) {
  const { hash } = useLocation();
  const { t } = useTranslation();
  return (
    <>
      <PageBanner title={t('home.welcome.title')} subtitle={t(`account.role.${user.role}`)} />
      <Container className="grid grid-cols-1 items-start gap-6 py-5 sm:py-8 lg:grid-cols-[minmax(0,1fr)_21rem]">
        {user.role === 'SEEKER' ? (
          <Suspense fallback={<Spinner label={t('feed.loading')} />}>
            <JobsForYou />
          </Suspense>
        ) : (
          <div className="space-y-6">
            <Suspense fallback={<Spinner />}>
              {user.role === 'ADMIN' ? <ReviewSummary /> : <RecentPosts />}
            </Suspense>
            {user.role === 'EMPLOYER' && <NextSteps role={user.role} />}
          </div>
        )}
        <aside className="space-y-5">
          {user.role !== 'EMPLOYER' && <NextSteps role={user.role} />}
          <AccountCard user={user} />
        </aside>
      </Container>
      {user.role !== 'ADMIN' && <LatestReviews />}
      {hash === '#how-it-works' && <HowItWorks showSignUp={false} />}
    </>
  );
}

function AccountCard({ user }: { user: Me }) {
  const { t } = useTranslation();
  return (
    <Card>
      <h2 className="section-title">{t('home.account.title')}</h2>
      <dl className="mt-4 grid grid-cols-2 gap-4 text-sm">
        <div className="col-span-2 border-b border-line pb-4">
          <dt className="text-muted">{t('home.account.email')}</dt>
          <dd className="mt-1 font-semibold text-ink">{user.email}</dd>
        </div>
        <div>
          <dt className="text-muted">{t('home.account.type')}</dt>
          <dd className="mt-1">
            <Badge>{t(`account.role.${user.role}`)}</Badge>
          </dd>
        </div>
        <div>
          <dt className="text-muted">{t('home.account.status')}</dt>
          <dd className="mt-1">
            <Badge tone={user.status === 'ACTIVE' ? 'success' : 'warning'}>
              <CircleCheck aria-hidden className="size-3.5" />
              {t(`account.status.${user.status}`)}
            </Badge>
          </dd>
        </div>
      </dl>
    </Card>
  );
}

function NextSteps({ role }: { role: Role }) {
  const { t } = useTranslation();
  return (
    <section aria-labelledby="quick-links">
      <h2 id="quick-links" className="section-title">{t('home.next.title')}</h2>
      <ul className="job-list mt-3">
        {NEXT_STEPS[role].map(({ text, label, icon: Icon, to }) => (
          <li key={text}>
            <Link to={to} className="focus-ring group flex items-center gap-3 rounded-panel p-4 hover:bg-brand-soft/40 sm:px-5">
              <Icon aria-hidden className="size-5 text-brand" />
              <div className="flex-1">
                <span className="block font-bold text-ink group-hover:text-brand">{t(label)}</span>{' '}
                <span className="mt-0.5 block text-sm text-muted">{t(text)}</span>
              </div>
              <ChevronRight aria-hidden className="size-5 text-muted" />
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

const GROUPS = [
  { key: 'seekers', role: 'SEEKER', icon: UserRound },
  { key: 'employers', role: 'EMPLOYER', icon: Building },
] as const;

const STEPS = ['step1', 'step2', 'step3'] as const;

function HowItWorks({ showSignUp }: { showSignUp: boolean }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (
    <section id="how-it-works" tabIndex={-1} aria-labelledby="how-it-works-title" className="scroll-mt-4 border-t border-line bg-white">
      <Container className="py-8 sm:py-12">
        <h2 id="how-it-works-title" className="font-display text-xl font-bold sm:text-2xl lg:text-[1.75rem]">
          {t('home.how.title')}
        </h2>
        <div className="mt-6 grid gap-y-8 max-md:divide-y max-md:divide-line md:grid-cols-2 md:divide-x md:divide-line">
          {GROUPS.map(({ key, role, icon: Icon }) => (
            <div key={key} className="flex flex-col max-md:first:pb-8 md:first:pr-8 md:last:pl-8 lg:first:pr-14 lg:last:pl-14">
              <h3 className="flex items-center gap-3 text-lg font-bold sm:text-xl">
                <Icon aria-hidden className="mx-1 size-6 text-brand" />
                {t(`home.how.${key}.title`)}
              </h3>
              <ol className="mt-6 flex-1">
                {STEPS.map((step, index) => (
                  <li key={step} className="relative flex gap-3 pb-5 last:pb-0 not-last:before:absolute not-last:before:inset-y-0 not-last:before:left-4 not-last:before:w-px not-last:before:bg-line-strong">
                    <span
                      aria-hidden
                      className="relative grid size-8 shrink-0 place-items-center rounded-full bg-brand-soft text-sm font-bold text-brand"
                    >
                      {formatNumber(index + 1, language)}
                    </span>
                    <span>
                      <span className="block font-bold text-ink">{t(`home.how.${key}.${step}.title`)}</span>
                      <span className="mt-1 block text-sm text-muted">{t(`home.how.${key}.${step}.text`)}</span>
                    </span>
                  </li>
                ))}
              </ol>
              {showSignUp && (
                <ButtonLink
                  to={`/register?role=${role}`}
                  variant={role === 'SEEKER' ? 'primary' : 'secondary'}
                  className="mt-6 sm:ml-11 sm:self-start"
                >
                  {t(`home.how.${key}.cta`)}
                  <ArrowRight aria-hidden className="size-4" />
                </ButtonLink>
              )}
            </div>
          ))}
        </div>
      </Container>
    </section>
  );
}
