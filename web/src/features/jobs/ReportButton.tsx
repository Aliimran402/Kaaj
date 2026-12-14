import { CircleCheck, Flag } from 'lucide-react';
import { useId, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { Button, ErrorAlert, TextAreaField } from '../../components/ui';
import { useCurrentUser } from '../auth/api';
import { loginPathFor } from '../auth/redirect';
import { REPORT_REASONS, useReport, type ReportReason, type ReportSubject } from './api';

/**
 * View: "Report this post" (M3-6) on a live post. A signed-in user picks a reason and can add a few words; the post goes
 * to the admins' queue, and a few reports hide it until an admin decides. Guests are offered to sign in. Who reported
 * a post is never shown to the employer.
 */
export function ReportButton({ jobId }: { jobId: string }) {
  const { t } = useTranslation();
  const location = useLocation();
  const { user, isLoading } = useCurrentUser();
  const [open, setOpen] = useState(false);

  if (isLoading) return null;
  if (!user) {
    return (
      <Link
        to={loginPathFor(location.pathname)}
        className="focus-ring inline-flex min-h-11 items-center gap-2 rounded font-semibold text-muted underline underline-offset-2 hover:text-ink"
      >
        <Flag aria-hidden className="size-4" />
        {t('report.signIn')}
      </Link>
    );
  }
  if (!open) {
    return (
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="focus-ring inline-flex min-h-11 items-center gap-2 rounded font-semibold text-danger hover:underline"
      >
        <Flag aria-hidden className="size-4" />
        {t('report.button')}
      </button>
    );
  }
  return (
    <ReportForm
      subjectType="JOB"
      subjectId={jobId}
      title={t('report.title')}
      thanks={t('report.thanks')}
      privacy={t('report.privacy')}
      onCancel={() => setOpen(false)}
    />
  );
}

/**
 * The report form itself: a reason, a few optional words, send. Once sent it says thank you in its place. Used for a
 * post (above) and for a chat message (M3-4, MessagesPage).
 */
export function ReportForm({
  subjectType,
  subjectId,
  title,
  thanks,
  privacy,
  onCancel,
  headingLevel = 2,
}: {
  subjectType: ReportSubject;
  subjectId: string;
  title: string;
  thanks: string;
  privacy: string;
  onCancel: () => void;
  headingLevel?: 2 | 3;
}) {
  const { t } = useTranslation();
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [details, setDetails] = useState('');
  const titleId = useId();
  const send = useReport(subjectType, subjectId);
  const Heading = headingLevel === 2 ? 'h2' : 'h3';

  if (send.isSuccess) {
    return (
      <p role="status" className="flex items-start gap-2 rounded-xl border border-success/30 bg-success-soft p-3 text-success">
        <CircleCheck aria-hidden className="mt-0.5 size-4 shrink-0" />
        {thanks}
      </p>
    );
  }
  return (
    <section aria-labelledby={titleId} className="space-y-3 rounded-xl border border-danger/30 bg-white p-4">
      <Heading id={titleId} className="flex items-center gap-2 font-bold text-danger">
        <Flag aria-hidden className="size-4" />
        {title}
      </Heading>
      <fieldset>
        <legend className="mb-2 text-sm font-semibold text-ink">{t('report.reason')}</legend>
        <div className="space-y-1">
          {REPORT_REASONS.map((value) => (
            <label key={value} className="flex min-h-11 cursor-pointer items-center gap-3 text-ink">
              <input
                type="radio"
                name={`${titleId}-reason`}
                value={value}
                checked={reason === value}
                onChange={() => setReason(value)}
                className="size-5 accent-danger"
              />
              {t(`report.reasons.${value}`)}
            </label>
          ))}
        </div>
      </fieldset>
      <TextAreaField
        label={t('report.details')}
        optional={t('common.optional')}
        rows={3}
        maxLength={500}
        placeholder={t('report.detailsPlaceholder')}
        value={details}
        onChange={(event) => setDetails(event.target.value)}
      />
      <ErrorAlert error={send.error} />
      <div className="flex flex-wrap gap-2">
        <Button
          variant="danger"
          disabled={!reason}
          loading={send.isPending}
          onClick={() => reason && send.mutate({ reason, details: details.trim() || null })}
        >
          {t('report.send')}
        </Button>
        <Button variant="ghost" onClick={onCancel}>
          {t('report.cancel')}
        </Button>
      </div>
      <p className="text-xs text-muted">{privacy}</p>
    </section>
  );
}
