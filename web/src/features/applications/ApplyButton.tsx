import { CircleCheck, Send, UserRoundPlus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router';
import { Alert, Button, ButtonLink, ErrorAlert, TextLink } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { useCurrentUser } from '../auth/api';
import { loginPathFor } from '../auth/redirect';
import { useSeekerProfile } from '../seeker-profile/api';
import { useApply, useMyApplicationFor } from './api';
import { ApplicationStatusBadge } from './parts';

/** Below this, the job seeker is reminded that a fuller profile helps (the profile is the application). */
const WEAK_PROFILE = 60;

/**
 * View: one-click apply on a live job page. Guests are offered to sign in; a job seeker without a profile is sent to
 * create one; a job seeker who applied sees where the application stands. Employers and admins see nothing.
 * `open`: false on a paused or closed post: nobody can apply, so only an existing application's status shows.
 */
export function ApplyButton({ jobId, open = true }: { jobId: string; open?: boolean }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const location = useLocation();
  const { user, isLoading } = useCurrentUser();
  const isSeeker = user?.role === 'SEEKER';
  const profile = useSeekerProfile({ enabled: isSeeker });
  const mine = useMyApplicationFor(jobId, { enabled: isSeeker });
  const apply = useApply();

  if (isLoading) return null;
  if (!user && !open) return null;
  if (!user) {
    return (
      <ButtonLink to={loginPathFor(location.pathname)} size="lg" className="w-full">
        <Send aria-hidden className="size-4" />
        {t('applications.apply.signIn')}
      </ButtonLink>
    );
  }
  if (!isSeeker) return null;
  if (profile.isPending || mine.isPending) {
    if (!open) return null;
    return (
      <Button size="lg" className="w-full" disabled>
        {t('applications.apply.button')}
      </Button>
    );
  }
  if (!open && !(mine.data && mine.data.status !== 'WITHDRAWN')) return null;
  if (profile.data === null) {
    return (
      <div className="space-y-2">
        <ButtonLink to="/seeker/profile/edit" size="lg" className="w-full">
          <UserRoundPlus aria-hidden className="size-4" />
          {t('applications.apply.createProfile')}
        </ButtonLink>
        <p className="text-xs text-muted">{t('applications.apply.createProfileHint')}</p>
      </div>
    );
  }

  const application = mine.data;
  if (application && application.status !== 'WITHDRAWN') {
    return (
      <div role="status" className="space-y-2 rounded-xl border border-success/30 bg-success-soft p-3">
        <p className="flex flex-wrap items-center gap-2 font-semibold text-success">
          <CircleCheck aria-hidden className="size-5" />
          {t('applications.apply.applied')}
          {application.status !== 'APPLIED' && <ApplicationStatusBadge status={application.status} />}
        </p>
        {apply.isSuccess && <p className="text-sm text-ink">{t('applications.apply.done')}</p>}
        <TextLink className="inline-flex min-h-touch items-center" to="/seeker/applications">{t('applications.apply.track')}</TextLink>
      </div>
    );
  }

  const completeness = profile.data?.completeness ?? 0;
  return (
    <div className="space-y-2">
      <Button size="lg" className="w-full" loading={apply.isPending} onClick={() => apply.mutate(jobId)}>
        {!apply.isPending && <Send aria-hidden className="size-4" />}
        {application ? t('applications.apply.again') : t('applications.apply.button')}
      </Button>
      <p className="text-xs text-muted">{t('applications.apply.hint')}</p>
      {completeness < WEAK_PROFILE && (
        <Alert tone="warning">
          <p>{t('applications.apply.weakProfile', { percent: formatNumber(completeness, language) })}</p>
          <TextLink to="/seeker/profile/edit">{t('applications.apply.improve')}</TextLink>
        </Alert>
      )}
      <ErrorAlert error={apply.error} />
    </div>
  );
}
