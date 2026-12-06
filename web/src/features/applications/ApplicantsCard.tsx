import { UsersRound } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { ButtonLink, Card } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { useApplicantCounts } from './api';
import { APPLICATION_STATUSES } from './types';

/** View: the applicants card on the employer's job page (M2-3): how many applied, how many are new, and the way in. */
export function ApplicantsCard({ jobId }: { jobId: string }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const counts = useApplicantCounts(jobId);
  if (!counts.data) return null;
  const total = APPLICATION_STATUSES.reduce((sum, status) => sum + counts.data[status], 0);
  const fresh = counts.data.APPLIED;
  return (
    <Card className="space-y-3">
      <h2 className="flex items-center gap-2 font-bold text-ink">
        <UsersRound aria-hidden className="size-5 text-brand" />
        {t('applications.card.title')}
      </h2>
      <p className="text-sm text-ink">
        {total === 0
          ? t('applications.card.none')
          : t('applications.card.total', { count: total, number: formatNumber(total, language) })}
        {fresh > 0 && (
          <span className="ml-1 font-semibold text-brand">
            {t('applications.card.new', { count: fresh, number: formatNumber(fresh, language) })}
          </span>
        )}
      </p>
      {total > 0 && (
        <ButtonLink to={`/employer/jobs/${jobId}/applicants`} variant="secondary" className="w-full">
          {t('applications.card.open')}
        </ButtonLink>
      )}
    </Card>
  );
}
