import { Check } from 'lucide-react';
import { useId } from 'react';
import { useTranslation } from 'react-i18next';
import { ErrorAlert } from '../../components/ui';
import { GapChips, ReasonList, ScoreBar } from '../matching/parts';
import { useApplicantMatch } from './api';

/**
 * View: how well an applicant fits the post (M3-2), on the applicant page: the score, every reason, the post's skills
 * they have, and what they lack as chips. Ranking orders the list and never hides anyone.
 */
export function ApplicantMatchSection({ applicationId }: { applicationId: string }) {
  const { t } = useTranslation();
  const titleId = useId();
  const match = useApplicantMatch(applicationId);
  if (match.isPending) return null;
  if (match.isError) return <ErrorAlert error={match.error} />;
  const summary = match.data.match;
  return (
    <section aria-labelledby={titleId} className="space-y-3 rounded-xl border border-line p-4">
      <h3 id={titleId} className="font-bold text-ink">
        {t('applications.applicants.match')}
      </h3>
      {summary == null ? (
        <p className="text-sm text-muted">{t('applications.applicants.noMatch')}</p>
      ) : (
        <>
          <ScoreBar score={summary.score} />
          <ReasonList reasons={summary.reasons} reader="employer" label={t('applications.applicants.reasons')} />
          {summary.matchedSkills.length > 0 && (
            <div>
              <h4 className="mb-1.5 text-sm font-semibold text-muted">{t('applications.applicants.matchedSkills')}</h4>
              <ul className="flex flex-wrap gap-1.5">
                {summary.matchedSkills.map((skill) => (
                  <li
                    key={skill}
                    className="inline-flex items-center gap-1 rounded-full border border-success/30 bg-success-soft px-2.5 py-0.5 text-xs font-semibold text-success"
                  >
                    <Check aria-hidden className="size-3.5" />
                    {skill}
                  </li>
                ))}
              </ul>
            </div>
          )}
          <div>
            <h4 className="mb-1.5 text-sm font-semibold text-muted">{t('applications.applicants.gaps')}</h4>
            {summary.gaps.length > 0 ? (
              <GapChips gaps={summary.gaps} label={t('applications.applicants.gaps')} />
            ) : (
              <p className="text-sm text-success">{t('applications.applicants.noGaps')}</p>
            )}
          </div>
        </>
      )}
    </section>
  );
}
