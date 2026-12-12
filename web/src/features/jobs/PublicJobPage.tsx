import { BadgeCheck, Bookmark, Building, CalendarDays, MapPin } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useLocation, useParams } from 'react-router';
import { MapPicker } from '../../components/MapPicker';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { Alert, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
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
 * View: a live job post as anyone sees it (/jobs/:id), with the wage up front and the employer's "Verified" badge.
 * Job search (M2-1) links its cards here. The side card has the save button (job seekers; guests are offered to sign
 * in), the distance from a job seeker's home area, the "Apply" button (M2-2) and "Report this post" (M3-6).
 */
export function PublicJobPage() {
  const { t } = useTranslation();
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
          </p>
        )}
        {wage && <p className="mt-3 text-2xl font-bold text-brand">{wage}</p>}
      </PageBanner>
      <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[minmax(0,1fr)_20rem] lg:items-start">
        <Card className="space-y-6">
          <JobFacts job={post} />
          {description && (
            <section>
              <h2 className="font-bold text-ink">{t('publicJob.about')}</h2>
              <p className="mt-2 whitespace-pre-line text-ink">{description}</p>
            </section>
          )}
          <JobRequirements job={post} />
          {!post.remote && post.latitude != null && post.longitude != null && (
            <section>
              <h2 className="mb-2 font-bold text-ink">{t('publicJob.where')}</h2>
              <MapPicker value={{ lat: post.latitude, lng: post.longitude }} readOnly height={220} />
            </section>
          )}
        </Card>
        <aside className="space-y-4 lg:sticky lg:top-6">
          <Card className="space-y-3 text-sm">
            <ApplyButton jobId={post.id} />
            {user?.role === 'SEEKER' && <SaveJobButton jobId={post.id} title={text.title(post)} wide />}
            {!user && !userLoading && (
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
            {post.expiresAt && (
              <p className="flex items-center gap-2 text-ink">
                <CalendarDays aria-hidden className="size-4 text-brand" />
                {t('publicJob.closesOn', { date: text.lastDay(post) })}
              </p>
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
            <ReportButton jobId={post.id} />
          </Card>
        </aside>
      </Container>
    </>
  );
}
