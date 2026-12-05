import { CircleX, Copy, Eye, Pause, Pencil, Play, Send, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { Alert, Button, ButtonLink, ErrorAlert } from '../../components/ui';
import { useDeleteDraft, useJobAction } from './api';
import { noticeFor, type Notice } from './notices';
import type { Job, JobAction } from './types';

const AFTER: Record<Exclude<JobAction, 'SUBMIT' | 'REPOST'>, Notice> = {
  PAUSE: 'paused',
  RESUME: 'resumed',
  CLOSE: 'closed',
};

type Props = {
  job: Job;
  /** After publish, pause, resume or close: the message to show. */
  onDone: (notice: Notice) => void;
  /** After a draft is deleted. */
  onDeleted: () => void;
  /** The "Open" button, for the list; the post's own page leaves it out. */
  showOpen?: boolean;
};

/**
 * View: the buttons for what the server allows in the post's status (job.allowedActions). Closing and deleting ask
 * first; a repost opens the new draft in the form, to check it before it is published.
 */
export function JobActions({ job, onDone, onDeleted, showOpen = false }: Props) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const action = useJobAction();
  const remove = useDeleteDraft();
  const [confirming, setConfirming] = useState<'CLOSE' | 'DELETE' | null>(null);
  const allowed = new Set(job.allowedActions);
  const busy = action.isPending || remove.isPending;

  function run(next: JobAction) {
    if (busy) return;
    remove.reset();
    action.mutate(
      { id: job.id, action: next },
      {
        onSuccess: (saved) => {
          setConfirming(null);
          if (next === 'REPOST') {
            void navigate(`/employer/jobs/${saved.id}/edit`, { state: { notice: 'reposted' satisfies Notice } });
          } else if (next === 'SUBMIT') {
            onDone(noticeFor(saved, true));
          } else if (next === 'RESUME' && saved.status === 'CLOSED') {
            onDone('expired'); // its time was over while it was paused
          } else {
            onDone(AFTER[next]);
          }
        },
      },
    );
  }

  function deleteDraft() {
    if (busy) return;
    action.reset();
    remove.mutate(job.id, { onSuccess: onDeleted });
  }

  if (confirming) {
    const closing = confirming === 'CLOSE';
    return (
      <Alert tone="warning">
        <p className="font-semibold">{t(closing ? 'employerJobs.confirm.closeTitle' : 'employerJobs.confirm.deleteTitle')}</p>
        <p className="text-ink">{t(closing ? 'employerJobs.confirm.closeText' : 'employerJobs.confirm.deleteText')}</p>
        <div className="flex flex-wrap gap-2 pt-1">
          <Button
            variant="danger"
            loading={busy}
            onClick={() => (closing ? run('CLOSE') : deleteDraft())}
          >
            {t(closing ? 'employerJobs.actions.confirmClose' : 'employerJobs.actions.confirmDelete')}
          </Button>
          <Button variant="secondary" onClick={() => setConfirming(null)}>
            {t('employerJobs.actions.cancel')}
          </Button>
        </div>
        <ErrorAlert error={action.error ?? remove.error} />
      </Alert>
    );
  }

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap gap-2">
        {showOpen && (
          <ButtonLink to={`/employer/jobs/${job.id}`} variant="secondary">
            <Eye aria-hidden className="size-4" />
            {t('employerJobs.actions.open')}
          </ButtonLink>
        )}
        {allowed.has('SUBMIT') && (
          <Button loading={action.isPending && action.variables?.action === 'SUBMIT'} onClick={() => run('SUBMIT')}>
            <Send aria-hidden className="size-4" />
            {t('employerJobs.actions.publish')}
          </Button>
        )}
        {allowed.has('EDIT') && (
          <ButtonLink to={`/employer/jobs/${job.id}/edit`} variant="secondary">
            <Pencil aria-hidden className="size-4" />
            {t('employerJobs.actions.edit')}
          </ButtonLink>
        )}
        {allowed.has('PAUSE') && (
          <Button
            variant="secondary"
            loading={action.isPending && action.variables?.action === 'PAUSE'}
            onClick={() => run('PAUSE')}
          >
            <Pause aria-hidden className="size-4" />
            {t('employerJobs.actions.pause')}
          </Button>
        )}
        {allowed.has('RESUME') && (
          <Button loading={action.isPending && action.variables?.action === 'RESUME'} onClick={() => run('RESUME')}>
            <Play aria-hidden className="size-4" />
            {t('employerJobs.actions.resume')}
          </Button>
        )}
        {allowed.has('REPOST') && (
          <Button loading={action.isPending && action.variables?.action === 'REPOST'} onClick={() => run('REPOST')}>
            <Copy aria-hidden className="size-4" />
            {t('employerJobs.actions.repost')}
          </Button>
        )}
        {allowed.has('CLOSE') && (
          <Button variant="danger" onClick={() => setConfirming('CLOSE')}>
            <CircleX aria-hidden className="size-4" />
            {t('employerJobs.actions.close')}
          </Button>
        )}
        {allowed.has('DELETE') && (
          <Button variant="danger" onClick={() => setConfirming('DELETE')}>
            <Trash2 aria-hidden className="size-4" />
            {t('employerJobs.actions.delete')}
          </Button>
        )}
      </div>
      <ErrorAlert error={action.error ?? remove.error} />
    </div>
  );
}
