import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, apiFetch } from '../../lib/api';
import type { CursorPage } from '../employer-profile/types';
import type { ApplicantDetail, Decision, Group, Interview, JobCount, MyApplication, StatusCounts } from './types';

// Controller (browser): one-click apply and tracking (M2-2), through SeekerApplicationController (job seekers) and
// EmployerApplicationController (employers). Pages call these hooks; they never call the server themselves.
// A post's applicants ranked by match (M3-2) come from features/employer-applicants/api.ts.

const MINE = '/api/v1/seeker/applications';
export const myApplicationsKey = ['my-applications'] as const;
export const applicantsKey = ['applicants'] as const;

// ---- job seekers

/** "My applications" in one tab, the latest first, 20 at a time. */
export function useMyApplications(group: Group) {
  return useInfiniteQuery({
    queryKey: [...myApplicationsKey, 'list', group],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams({ group });
      if (pageParam) params.set('cursor', pageParam);
      return apiFetch<CursorPage<MyApplication>>(`${MINE}?${params.toString()}`, { signal });
    },
    getNextPageParam: (last) => last.nextCursor,
  });
}

export function useMyApplicationCounts() {
  return useQuery({
    queryKey: [...myApplicationsKey, 'counts'],
    queryFn: ({ signal }) => apiFetch<StatusCounts>(`${MINE}/counts`, { signal }),
  });
}

/** The job seeker's application to one post, or null when they haven't applied. Only for job seekers. */
export function useMyApplicationFor(jobId: string, { enabled }: { enabled: boolean }) {
  return useQuery({
    queryKey: [...myApplicationsKey, 'job', jobId],
    queryFn: async ({ signal }) => {
      try {
        return await apiFetch<MyApplication>(`${MINE}/job/${jobId}`, { signal });
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) return null;
        throw error;
      }
    },
    enabled,
  });
}

function useRefreshMine() {
  const queryClient = useQueryClient();
  return (application: MyApplication) => {
    if (application.job) queryClient.setQueryData([...myApplicationsKey, 'job', application.job.id], application);
    void queryClient.invalidateQueries({ queryKey: [...myApplicationsKey, 'list'] });
    void queryClient.invalidateQueries({ queryKey: [...myApplicationsKey, 'counts'] });
  };
}

/** One-click apply with the Kaaj profile; applying twice is safe (the server returns the same application). */
export function useApply() {
  const refresh = useRefreshMine();
  return useMutation({
    mutationFn: (jobId: string) => apiFetch<MyApplication>(MINE, { method: 'POST', body: { jobId } }),
    onSuccess: refresh,
  });
}

export function useWithdraw() {
  const refresh = useRefreshMine();
  return useMutation({
    mutationFn: (applicationId: string) => apiFetch<MyApplication>(`${MINE}/${applicationId}/withdraw`, { method: 'POST' }),
    onSuccess: refresh,
  });
}

// ---- employers

export function useApplicantCounts(jobId: string | undefined) {
  return useQuery({
    queryKey: [...applicantsKey, jobId, 'counts'],
    queryFn: ({ signal }) => apiFetch<StatusCounts>(`/api/v1/employer/jobs/${jobId}/applications/counts`, { signal }),
    enabled: Boolean(jobId),
  });
}

/**
 * One application, opened by the employer. Opening it marks a new one "viewed" on the server, so the post's lists and
 * counts are refreshed afterwards.
 */
export function useApplicant(applicationId: string | null) {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: [...applicantsKey, 'one', applicationId],
    queryFn: async ({ signal }) => {
      const detail = await apiFetch<ApplicantDetail>(`/api/v1/employer/applications/${applicationId}`, { signal });
      void queryClient.invalidateQueries({ queryKey: [...applicantsKey, detail.jobId] });
      void queryClient.invalidateQueries({ queryKey: [...applicantsKey, 'by-job'] });
      return detail;
    },
    enabled: Boolean(applicationId),
    staleTime: 0,
  });
}

/**
 * The employer's decision, with an optional note the job seeker sees. INTERVIEWED needs the interview's day, time and
 * place (M3-2); the server refuses them with any other decision.
 */
export function useDecide(applicationId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ status, note, interview }: { status: Decision; note: string; interview?: Interview }) =>
      apiFetch<ApplicantDetail>(`/api/v1/employer/applications/${applicationId}/status`, {
        method: 'POST',
        body: { status, note: note.trim() === '' ? null : note.trim(), ...(interview ? { interview } : {}) },
      }),
    onSuccess: (detail) => {
      queryClient.setQueryData([...applicantsKey, 'one', applicationId], detail);
      void queryClient.invalidateQueries({ queryKey: [...applicantsKey, detail.jobId] });
      void queryClient.invalidateQueries({ queryKey: [...applicantsKey, 'by-job'] });
    },
  });
}

/** M3-2: how many people applied to each of the employer's posts (withdrawn ones left out), for "My jobs". */
export function useApplicantCountsByJob() {
  return useQuery({
    queryKey: [...applicantsKey, 'by-job'],
    queryFn: ({ signal }) => apiFetch<JobCount[]>('/api/v1/employer/applications/counts-by-job', { signal }),
  });
}
