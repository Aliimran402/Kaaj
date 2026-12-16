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
import { Link, useLocation, useNavigate } from 'react-router';
import workersSmall from '../../assets/kaaj-workers-480.webp';
import workers from '../../assets/kaaj-workers-960.webp';
import { Badge, Button, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner, TextLink } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useCurrentUser, type Me, type Role } from '../auth/api';
import { useJobSearch } from '../jobs/api';
import { NO_FILTERS, toSearchParams } from '../jobs/filters';
import { JobCardSkeletons, JobResultCard } from '../jobs/JobResultCard';
import { JobSearchForm } from '../jobs/JobSearchForm';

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
  const { t } = useTranslation();
  const navigate = useNavigate();
  return (
    <>
      <section className="overflow-clip border-b border-line bg-brand-soft">
        <Container className="grid items-end gap-x-6 md:grid-cols-[1.15fr_1fr] lg:grid-cols-2">
          <div className="relative z-10 pt-7 md:py-10 lg:py-14">
            <h1 className="text-[1.75rem] leading-snug font-bold tracking-tight text-ink sm:text-4xl md:text-3xl lg:text-[2.375rem] xl:text-[2.7rem]">
              {t('home.hero.title')}{' '}
              <span className="block text-brand">{t('home.hero.nearby')}</span>
            </h1>
            <p className="mt-3 max-w-lg text-muted sm:text-lg">{t('home.hero.subtitle')}</p>
            <JobSearchForm onSearch={(q) => void navigate({ pathname: '/jobs', search: toSearchParams({ ...NO_FILTERS, q }).toString() })} />
            <div className="mt-2 flex flex-wrap items-center gap-x-5 text-sm">
              <Link to="/jobs" className="focus-ring inline-flex min-h-touch items-center gap-1.5 rounded font-semibold text-brand hover:underline">
                {t('home.hero.browse')} <ArrowRight aria-hidden className="size-4" />
              </Link>
              <Link to="/register?role=EMPLOYER" className="focus-ring inline-flex min-h-touch items-center gap-1.5 rounded font-semibold text-ink hover:underline">
                <Building aria-hidden className="size-4" />{t('home.hero.hiring')}
              </Link>
            </div>
          </div>
          <img
            src={workersSmall}
            srcSet={`${workersSmall} 480w, ${workers} 960w`}
            sizes="(max-width: 767px) 268px, (max-width: 1100px) 46vw, 552px"
            width="960"
            height="640"
            alt=""
            className="mx-auto w-[16.75rem] md:w-full"
          />
        </Container>
      </section>
      {!offline && <LatestJobs />}
      <HowItWorks showSignUp />
    </>
  );
}

/** Uses the same query as an unfiltered search, including its cache and logged-out permissions. */
function LatestJobs() {
  const { t } = useTranslation();
  const search = useJobSearch(NO_FILTERS);
  const jobs = search.data?.pages[0]?.items.slice(0, 3) ?? [];
  return (
    <Container className="py-5 sm:py-8">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <h2 className="section-title sm:text-2xl">{t('home.hero.latest')}</h2>
        <TextLink to="/jobs" className="inline-flex min-h-touch items-center gap-2 text-sm">
          {t('home.hero.all')} <ArrowRight aria-hidden className="size-4" />
        </TextLink>
      </div>
      {search.isPending && <JobCardSkeletons count={2} />}
      {search.isError && (
        <ErrorAlert error={search.error}>
          <Button variant="secondary" onClick={() => void search.refetch()}>{t('common.tryAgain')}</Button>
        </ErrorAlert>
      )}
      {search.isSuccess && (jobs.length ? (
        <ul className="job-list" aria-label={t('home.hero.latest')}>
          {jobs.map((job) => <li key={job.id}><JobResultCard job={job} /></li>)}
        </ul>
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
      {hash === '#how-it-works' && <HowItWorks showSignUp={false} />}
    </>
  );
}

function AccountCard({ user }: { user: Me }) {
  const { t } = useTranslation();
  return (
    <Card>
      <h2 className="section-title">{t('home.account.title')}</h2>
      <dl className="mt-4 space-y-4 text-sm">
        <div>
          <dt className="text-muted">{t('home.account.email')}</dt>
          <dd className="font-semibold break-all text-ink">{user.email}</dd>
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
      <ul className="mt-3 divide-y divide-line rounded-panel border border-line bg-white">
        {NEXT_STEPS[role].map(({ text, label, icon: Icon, to }) => (
          <li key={text}>
            <Link to={to} className="focus-ring flex items-center gap-3 rounded-panel px-4 py-4 hover:bg-brand-soft sm:px-5">
              <Icon aria-hidden className="size-5 text-brand" />
              <div className="flex-1">
                <span className="block font-bold text-brand">{t(label)}</span>{' '}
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
    <section id="how-it-works" aria-labelledby="how-it-works-title" className="scroll-mt-4 border-t border-line bg-white">
      <Container className="py-7 sm:py-10">
        <h2 id="how-it-works-title" className="text-2xl font-bold tracking-tight text-ink sm:text-3xl">
          {t('home.how.title')}
        </h2>
        <div className="mt-6 grid gap-8 md:grid-cols-2 md:gap-16">
          {GROUPS.map(({ key, role, icon: Icon }) => (
            <div key={key} className="flex flex-col">
              <h3 className="flex items-center gap-3 text-lg font-bold text-ink">
                <span className="text-brand">
                  <Icon aria-hidden className="size-5" />
                </span>
                {t(`home.how.${key}.title`)}
              </h3>
              <ol className="mt-5 flex-1 space-y-4">
                {STEPS.map((step, index) => (
                  <li key={step} className="flex gap-3">
                    <span
                      aria-hidden
                      className="grid size-7 shrink-0 place-items-center rounded-full border border-brand/20 bg-brand-soft text-sm font-bold text-brand"
                    >
                      {formatNumber(index + 1, language)}
                    </span>
                    <span>
                      <span className="block font-semibold text-ink">{t(`home.how.${key}.${step}.title`)}</span>
                      <span className="block text-sm text-muted">{t(`home.how.${key}.${step}.text`)}</span>
                    </span>
                  </li>
                ))}
              </ol>
              {showSignUp && (
                <ButtonLink to={`/register?role=${role}`} variant="secondary" className="mt-6 self-start">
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
