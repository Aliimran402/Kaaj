import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, ErrorAlert, TextAreaField } from '../../components/ui';
import { useDecide } from '../applications/api';
import { EmployerNote } from '../applications/parts';
import type { ApplicantDetail, Decision, Interview } from '../applications/types';
import { MessageButton } from '../messaging/MessageButton';
import { CHAT_OPEN_STATUSES } from '../messaging/types';
import { InterviewForm } from './InterviewForm';

const VARIANT: Record<Decision, 'primary' | 'secondary' | 'danger'> = {
  SHORTLISTED: 'secondary',
  INTERVIEWED: 'secondary',
  HIRED: 'primary',
  NOT_SELECTED: 'danger',
};

/**
 * View: the employer's quick actions on an application (M3-2): shortlist, call for an interview (the day, time and
 * place form), hire, or decline after seeing the polite message the job seeker will get. An optional note goes with
 * any of them. The server decides which actions the application allows.
 */
export function DecisionPanel({ detail }: { detail: ApplicantDetail }) {
  const { t } = useTranslation();
  const decide = useDecide(detail.id);
  const [note, setNote] = useState('');
  const [step, setStep] = useState<'choose' | 'interview' | 'decline'>('choose');
  const chatOpen = CHAT_OPEN_STATUSES.includes(detail.status);
  const message = chatOpen && (
    <MessageButton applicationId={detail.id} label={t('messaging.chat.messageApplicant')} variant="secondary" />
  );
  // Hired: nothing left to decide, but the chat stays open (M3-4).
  if (detail.allowedDecisions.length === 0) return chatOpen ? <section className="border-t border-line pt-4">{message}</section> : null;

  const send = (status: Decision, interview?: Interview) =>
    decide.mutate(
      { status, note, interview },
      {
        onSuccess: () => {
          setNote('');
          setStep('choose');
        },
      },
    );
  const back = () => {
    decide.reset();
    setStep('choose');
  };

  return (
    <section className="space-y-3 border-t border-line pt-4">
      <h3 className="font-bold text-ink">{t('applications.applicants.decide')}</h3>
      <TextAreaField
        label={t('applications.applicants.note')}
        optional={t('common.optional')}
        hint={t('applications.applicants.noteHint')}
        rows={2}
        maxLength={300}
        value={note}
        onChange={(event) => setNote(event.target.value)}
      />
      {step === 'choose' && (
        <div className="flex flex-wrap gap-2">
          {detail.allowedDecisions.map((decision) => (
            <Button
              key={decision}
              variant={VARIANT[decision]}
              loading={decide.isPending && decide.variables?.status === decision}
              disabled={decide.isPending}
              onClick={() => {
                decide.reset();
                if (decision === 'INTERVIEWED') setStep('interview');
                else if (decision === 'NOT_SELECTED') setStep('decline');
                else send(decision);
              }}
            >
              {t(`applications.applicants.decisions.${decision}`)}
            </Button>
          ))}
        </div>
      )}
      {step === 'interview' && (
        <InterviewForm pending={decide.isPending} onSubmit={(interview) => send('INTERVIEWED', interview)} onCancel={back} />
      )}
      {step === 'decline' && (
        <div className="space-y-3 rounded-xl border border-line bg-page p-4">
          <p className="text-sm font-semibold text-ink">{t('applications.applicants.decline.preview')}</p>
          <blockquote className="rounded-lg border-l-4 border-brand/40 bg-white p-3 text-sm text-ink">
            {t('applications.mine.explain.NOT_SELECTED')}
          </blockquote>
          {note.trim() && <EmployerNote note={note.trim()} />}
          <div className="flex flex-wrap gap-2">
            <Button variant="danger" loading={decide.isPending} onClick={() => send('NOT_SELECTED')}>
              {t('applications.applicants.decline.send')}
            </Button>
            <Button variant="secondary" disabled={decide.isPending} onClick={back}>
              {t('applications.applicants.decline.cancel')}
            </Button>
          </div>
        </div>
      )}
      <ErrorAlert error={decide.error} />
      {/* M3-4: the chat about this application, from the shortlist on (/messages/:id) */}
      {message}
    </section>
  );
}
