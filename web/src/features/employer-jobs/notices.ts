import type { Job } from './types';

// Model: the messages shown after a change to a post (employerJobs.notices.*).

export type Notice =
  | 'published'
  | 'awaiting'
  | 'saved'
  | 'changesSaved'
  | 'paused'
  | 'resumed'
  | 'expired'
  | 'closed'
  | 'deleted'
  | 'reposted'
  | 'deadlineSaved'
  | 'deadlineRemoved';

/** What happened to a post that was just published or saved, as a notice. */
export function noticeFor(job: Job, published: boolean): Notice {
  if (job.awaitingVerification) return 'awaiting';
  if (job.status === 'CLOSED' && job.statusReason === 'EXPIRED') return 'expired';
  if (published && job.status === 'PUBLISHED') return 'published';
  return job.status === 'DRAFT' ? 'saved' : 'changesSaved';
}
