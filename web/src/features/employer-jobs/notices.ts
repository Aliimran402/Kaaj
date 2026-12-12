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
  | 'deadlineRemoved'
  | 'checking'
  | 'inReview'
  | 'blocked';

/** What happened to a post that was just published or saved, as a notice. */
export function noticeFor(job: Job, published: boolean): Notice {
  if (job.awaitingVerification) return 'awaiting';
  if (job.status === 'CLOSED' && job.statusReason === 'EXPIRED') return 'expired';
  // Scam screening (M3-6) decides as the post is published or changed
  if (job.status === 'BLOCKED') return 'blocked';
  if (job.status === 'IN_REVIEW') return job.statusReason === 'SCREENING' ? 'checking' : 'inReview';
  if (published && job.status === 'PUBLISHED') return 'published';
  return job.status === 'DRAFT' ? 'saved' : 'changesSaved';
}

/** A blocked post is bad news, a post held for review a warning; everything else went as asked. */
export function noticeTone(notice: Notice): 'success' | 'warning' | 'error' | 'info' {
  if (notice === 'blocked') return 'error';
  if (notice === 'inReview') return 'warning';
  if (notice === 'checking') return 'info';
  return 'success';
}
