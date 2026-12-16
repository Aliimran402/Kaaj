import { BadgeCheck, Bookmark, Building, CalendarDays, MapPin } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useLocation, useParams } from 'react-router';
import { MapPicker } from '../../components/MapPicker';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { Alert, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner, TextLink } from '../../components/ui';
import { formatDate } from '../../lib/format';
import { distanceKm, roundKm } from '../../lib/geo';
import { usePageTitle } from '../../lib/usePageTitle';
import { ApplyButton } from '../applications/ApplyButton';
import { useCurrentUser } from '../auth/api';
import { loginPathFor } from '../auth/redirect';
import { useJobText } from '../employer-jobs/jobText';
import { JobFacts, JobRequirements } from '../employer-jobs/parts';
import { useHomeArea, usePublicJob } from './api';
import { ReportButton } from './ReportButton';
import { SaveJobButton } from './SaveJobButton';
import { useSearchText } from './searchText';

/**
 * View: a job post as anyone sees it (/jobs/:id), with the wage up front and the employer's "Verified" badge.
 * Job search (M2-1) links its cards here. The side card has the save button (job seekers; guests are offered to sign
 * in), the distance from a job seeker's home area, the "Apply" button (M2-2) and "Report this post" (M3-6).
 * A paused or closed post keeps its page, so saved and applied-to links still make sense: it says so, and offers no
 * apply or save (a job seeker who applied still sees where the application stands, and a saved post can be removed).
 */
export function PublicJobPage() {
  const { t, i18n } = useTranslation();
  const { id } = useParams();
  const location = useLocation();
  const job = usePublicJob(id);
  const text = useJobText();
  const searchText = useSearchText();
  const { user, isLoading: userLoading } = useCurrentUser();
  const home = useHomeArea();
  usePageTitle(job.data ? text.title(job.data) : t('publicJob.title'));

  if (job.isPending) return <Spinner />;
  if (job.isError) {
    return (
      <Container className="space-y-4 py-8">
        <ErrorAlert error={job.error} />
        <ButtonLink to="/" variant="secondary">
          {t('common.goHome')}
        </ButtonLink>
      </Container>
    );
  }

  const post = job.data;
  const open = post.state === 'OPEN';
  const notice = post.state === 'OPEN' ? null : post.state;
  const wage = text.wage(post);
  const description = text.description(post);
  const fromHome =
    home && !post.remote && post.latitude != null && post.longitude != null
      ? roundKm(distanceKm(home, { lat: post.latitude, lng: post.longitude }))
      : null;
  return (
    <>
      <PageBanner title={text.title(post)}>
        {post.employer && (
          <p className="mt-3 flex flex-wrap items-center gap-2 text-muted">
            <Building aria-hidden className="size-4" />
            <span className="font-semibold text-ink">{post.employer.name}</span>
            <VerifiedBadge verified={post.employer.verified} />
            <TextLink to={`/businesses/${post.employer.id}`} className="inline-flex min-h-touch items-center text-sm">
              {t('reviews.view')}
            </TextLink>
          </p>
        )}
        <div className="mt-3 flex flex-wrap items-center gap-x-6 gap-y-1">
          {wage && <p className="text-xl font-bold text-brand sm:text-2xl">{wage}</p>}
          <p className="flex items-center gap-1.5 font-semibold text-ink">
            <MapPin aria-hidden className="size-5 text-brand" />
            {text.place(post) || t('common.notSet')}
          </p>
        </div>
      </PageBanner>
      <Container className="grid grid-cols-1 gap-4 py-4 sm:gap-6 sm:py-7 lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start">
        <Card className="space-y-6">
          {notice && (
            <Alert tone={notice === 'CLOSED' ? 'warning' : 'info'}>
              <p className="font-semibold">{t(`publicJob.state.${notice}`)}</p>
              <ButtonLink to="/jobs" variant="secondary" className="mt-2">
                {t('publicJob.findOthers')}
              </ButtonLink>
            </Alert>
          )}
          <JobFacts job={post} summaryShown />
          {description && (
            <section>
              <h2 className="section-title">{t('publicJob.about')}</h2>
              <p className="mt-2 whitespace-pre-line text-ink">{description}</p>
            </section>
          )}
          <JobRequirements job={post} />
          {!post.remote && post.latitude != null && post.longitude != null && (
            <section>
              <h2 className="section-title mb-3">{t('publicJob.where')}</h2>
              <MapPicker value={{ lat: post.latitude, lng: post.longitude }} readOnly height={220} />
            </section>
          )}
        </Card>
        <aside className={open ? 'max-lg:order-first lg:sticky lg:top-6' : ''}>
          <Card className="space-y-3 text-sm">
            <ApplyButton jobId={post.id} open={open} />
            {user?.role === 'SEEKER' && (
              <SaveJobButton jobId={post.id} title={text.title(post)} wide onlyIfSaved={!open} />
            )}
            {open && !user && !userLoading && (
              <ButtonLink to={loginPathFor(location.pathname)} variant="secondary" className="w-full">
                <Bookmark aria-hidden className="size-4" />
                {t('jobSearch.save.signIn')}
              </ButtonLink>
            )}
            {home && fromHome != null && (
              <p className="flex items-center gap-2 text-ink">
                <MapPin aria-hidden className="size-4 shrink-0 text-brand" />
                {fromHome < 0.1
                  ? t('publicJob.nearHome', { area: home.area })
                  : t('publicJob.fromHome', {
                      km: searchText.number(fromHome, { maximumFractionDigits: 1 }),
                      area: home.area,
                    })}
              </p>
            )}
            {post.state === 'CLOSED' ? (
              <p className="flex items-center gap-2 text-ink">
                <CalendarDays aria-hidden className="size-4 text-brand" />
                {t('publicJob.closedOn', { date: formatDate(post.closedAt, i18n.resolvedLanguage ?? 'bn') })}
              </p>
            ) : (
              post.expiresAt && (
                <p className="flex items-center gap-2 text-ink">
                  <CalendarDays aria-hidden className="size-4 text-brand" />
                  {t('publicJob.closesOn', { date: text.lastDay(post) })}
                </p>
              )
            )}
            {post.employer?.verified && (
              <p className="flex items-start gap-2 text-ink">
                <BadgeCheck aria-hidden className="mt-0.5 size-4 shrink-0 text-success" />
                {t('publicJob.verifiedNote')}
              </p>
            )}
            <Alert tone="info">
              <p>{t('publicJob.safety')}</p>
            </Alert>
            {post.state !== 'CLOSED' && <ReportButton jobId={post.id} />}
          </Card>
        </aside>
      </Container>
    </>
  );
}
