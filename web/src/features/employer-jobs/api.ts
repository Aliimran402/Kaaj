import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type { CursorPage } from '../employer-profile/types';
import type { Job, JobAction, JobCounts, JobDraft, JobInput, JobStatus, Screening } from './types';

// Controller (browser): the employer's own job posts, through EmployerJobController (M2-3).
// Pages call these hooks; they never call the server themselves.

const PATH = '/api/v1/employer/jobs';
export const employerJobsKey = ['employer-jobs'] as const;
const oneKey = (id: string) => [...employerJobsKey, 'one', id] as const;
const SCREENING_POLL_MS = 5000;

/** "My jobs": newest first, 20 at a time ("Show more" loads the next page); one status or all, and a title search. */
export function useMyJobs(status: JobStatus | null, query: string) {
  return useInfiniteQuery({
    queryKey: [...employerJobsKey, 'list', status ?? 'ALL', query],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams({ size: '20' });
      if (status) params.set('status', status);
      if (query) params.set('q', query);
      if (pageParam) params.set('cursor', pageParam);
      return apiFetch<CursorPage<Job>>(`${PATH}?${params}`, { signal });
    },
    getNextPageParam: (last) => last.nextCursor,
  });
}

/** How many posts each tab has. */
export function useJobCounts() {
  return useQuery({
    queryKey: [...employerJobsKey, 'counts'],
    queryFn: ({ signal }) => apiFetch<JobCounts>(`${PATH}/counts`, { signal }),
  });
}

/**
 * One of the employer's posts; nothing is fetched without an id (the "Post a job" form). While scam screening is still
 * checking it (M3-6, usually seconds), it is asked again every few seconds, so the page shows the outcome on its own.
 */
export function useJob(id: string | undefined) {
  return useQuery({
    queryKey: oneKey(id ?? ''),
    queryFn: ({ signal }) => apiFetch<Job>(`${PATH}/${id}`, { signal }),
    enabled: Boolean(id),
    refetchInterval: (query) => (query.state.data?.statusReason === 'SCREENING' ? SCREENING_POLL_MS : false),
  });
}

/** After any change: keep the changed post, and reload the lists and the counts. */
function useKeepJob() {
  const queryClient = useQueryClient();
  return (job: Job) => {
    queryClient.setQueryData(oneKey(job.id), job);
    void queryClient.invalidateQueries({ queryKey: [...employerJobsKey, 'list'] });
    void queryClient.invalidateQueries({ queryKey: [...employerJobsKey, 'counts'] });
  };
}

/**
 * Saves a new post; submit: true also publishes it (or keeps it waiting for verification). The same idempotency key
 * on a retry (a double tap, a lost answer on a bad connection) never creates a second post.
 */
export function useCreateJob() {
  const keep = useKeepJob();
  return useMutation({
    mutationFn: ({ input, submit, idempotencyKey }: { input: JobInput; submit: boolean; idempotencyKey: string }) =>
      apiFetch<Job>(`${PATH}?submit=${submit}`, {
        method: 'POST',
        body: input,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    onSuccess: keep,
  });
}

/** Edits a post; a draft can be published at the same time (submit: true). Live posts stay live. */
export function useUpdateJob() {
  const keep = useKeepJob();
  return useMutation({
    mutationFn: ({ id, input, submit }: { id: string; input: JobInput; submit: boolean }) =>
      apiFetch<Job>(`${PATH}/${id}?submit=${submit}`, { method: 'PUT', body: input }),
    onSuccess: keep,
  });
}

/** Publish (a draft), pause, resume, close or repost. A repost answers with the new draft. */
export function useJobAction() {
  const keep = useKeepJob();
  return useMutation({
    mutationFn: ({ id, action }: { id: string; action: JobAction }) =>
      apiFetch<Job>(`${PATH}/${id}`, { method: 'PATCH', body: { action } }),
    onSuccess: keep,
  });
}

/** Sets, changes or removes (null) the last day to apply of a draft, live or paused post. */
export function useSetDeadline() {
  const keep = useKeepJob();
  return useMutation({
    mutationFn: ({ id, deadline }: { id: string; deadline: string | null }) =>
      apiFetch<Job>(`${PATH}/${id}/deadline`, { method: 'PUT', body: { deadline } }),
    onSuccess: keep,
  });
}

/** Deletes a draft (posts that were ever published are closed instead). */
export function useDeleteDraft() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => apiFetch<void>(`${PATH}/${id}`, { method: 'DELETE' }),
    onSuccess: (_, id) => {
      queryClient.removeQueries({ queryKey: oneKey(id) });
      void queryClient.invalidateQueries({ queryKey: [...employerJobsKey, 'list'] });
      void queryClient.invalidateQueries({ queryKey: [...employerJobsKey, 'counts'] });
    },
  });
}

/**
 * The job-post assistant (M3-5): one sentence in, a draft in both languages out, with questions and warnings. Nothing
 * is saved. 400 for a text under 3 or over 500 characters, 429 over the daily limit.
 */
export function useJobDraft() {
  return useMutation({
    mutationFn: (text: string) => apiFetch<JobDraft>(`${PATH}/drafts`, { method: 'POST', body: { text } }),
  });
}

/** Why a post is held back or blocked (M3-6). Asked again whenever the post's status or reason changes. */
export function useJobScreening(job: Job | undefined) {
  const held = job != null && (job.status === 'IN_REVIEW' || job.status === 'BLOCKED');
  return useQuery({
    queryKey: [...oneKey(job?.id ?? ''), 'screening', job?.status, job?.statusReason],
    queryFn: ({ signal }) => apiFetch<Screening>(`${PATH}/${job?.id}/screening`, { signal }),
    enabled: held,
  });
}
