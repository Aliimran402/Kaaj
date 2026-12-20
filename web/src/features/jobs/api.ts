import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import { useCurrentUser } from '../auth/api';
import type { PublicJob } from '../employer-jobs/types';
import type { CursorPage } from '../employer-profile/types';
import { useSeekerProfile } from '../seeker-profile/api';
import type { SearchChange } from './conversation';
import { toSearchParams, type JobFilters } from './filters';
import type { HomeArea, SavedJob, SavedJobIds, SearchResult } from './types';

// Controller (browser): a live job post as anyone sees it, through PublicJobController (M2-3); job search, through
// JobSearchController (M2-1); and the job seeker's saved jobs, through SavedJobController (M2-1).
// Applying (M2-2) can add its hooks here. Reporting a post (M3-6) goes through TrustController.

const SEARCH_PATH = '/api/v1/jobs';
const SAVED_PATH = '/api/v1/seeker/saved-jobs';
export const savedJobsKey = ['saved-jobs'] as const;
const savedIdsKey = [...savedJobsKey, 'ids'] as const;

export function useSearchSettings(isSeeker: boolean) {
  return useQuery({
    queryKey: ['jobs', 'interpret', 'settings'],
    queryFn: ({ signal }) => apiFetch<{ aiEnabled: boolean }>(`${SEARCH_PATH}/interpret/settings`, { signal }),
    enabled: isSeeker,
    staleTime: 5 * 60 * 1000,
  });
}

export function useInterpretSearch() {
  return useMutation({
    mutationFn: (body: { text: string; useAi: boolean }) =>
      apiFetch<SearchChange>(`${SEARCH_PATH}/interpret`, { method: 'POST', body }),
    retry: false,
    gcTime: 0,
  });
}

/** A published post whose time isn't over (its closing date, or 30 days); 404 (ApiError) for anything else. */
export function usePublicJob(id: string | undefined) {
  return useQuery({
    queryKey: ['jobs', 'public', id],
    queryFn: ({ signal }) => apiFetch<PublicJob>(`/api/v1/jobs/${id}`, { signal }),
    enabled: Boolean(id),
  });
}

/**
 * Search results, 20 at a time: the next page starts after the last result (infinite scroll, or "Show more"). Waits
 * for the signed-in user, because a job seeker's distances are measured from their home area.
 */
export function useJobSearch(filters: JobFilters) {
  const { user, isLoading } = useCurrentUser();
  const query = toSearchParams(filters).toString();
  return useInfiniteQuery({
    queryKey: ['jobs', 'search', user?.id ?? 'guest', query],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams(query);
      if (pageParam) params.set('cursor', pageParam);
      const text = params.toString();
      return apiFetch<SearchResult>(text ? `${SEARCH_PATH}?${text}` : SEARCH_PATH, { signal });
    },
    getNextPageParam: (last) => last.nextCursor,
    enabled: !isLoading,
  });
}

/** The signed-in job seeker's home area with its pin, for distances; null for anyone else, or without a pin. */
export function useHomeArea(): HomeArea | null {
  const { user } = useCurrentUser();
  const isSeeker = user?.role === 'SEEKER';
  const profile = useSeekerProfile({ enabled: isSeeker });
  const data = isSeeker ? profile.data : null;
  if (!data || data.homeLatitude == null || data.homeLongitude == null) return null;
  return { area: data.homeArea, lat: data.homeLatitude, lng: data.homeLongitude };
}

/**
 * Save or remove one post, for the bookmark button. canSave is true only for job seekers (the server allows only
 * them). The bookmark changes at once and changes back if the server refuses (409 at the most saved jobs).
 */
export function useSavedJob(jobId: string) {
  const { user } = useCurrentUser();
  const canSave = user?.role === 'SEEKER';
  const queryClient = useQueryClient();
  const ids = useQuery({
    queryKey: savedIdsKey,
    queryFn: ({ signal }) => apiFetch<SavedJobIds>(`${SAVED_PATH}/ids`, { signal }).then((view) => view.jobIds),
    enabled: canSave,
  });
  const mutation = useMutation({
    mutationFn: (save: boolean) => apiFetch<void>(`${SAVED_PATH}/${jobId}`, { method: save ? 'PUT' : 'DELETE' }),
    onMutate: async (save) => {
      await queryClient.cancelQueries({ queryKey: savedIdsKey });
      const before = queryClient.getQueryData<string[]>(savedIdsKey);
      queryClient.setQueryData<string[]>(savedIdsKey, (current = []) => {
        const others = current.filter((id) => id !== jobId);
        return save ? [jobId, ...others] : others;
      });
      return { before };
    },
    onError: (_error, _save, context) => {
      if (context?.before) queryClient.setQueryData(savedIdsKey, context.before);
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: savedJobsKey });
    },
  });
  const saved = ids.data?.includes(jobId) ?? false;
  return {
    canSave,
    /** The saved ids have loaded, so `saved` is known. */
    ready: ids.isSuccess,
    saved,
    toggle: () => {
      mutation.reset();
      mutation.mutate(!saved);
    },
    isPending: mutation.isPending,
    error: mutation.error,
  };
}

/** The job seeker's saved jobs, the most recently saved first, 20 at a time; closed posts are marked, not left out. */
export function useSavedJobs() {
  return useInfiniteQuery({
    queryKey: [...savedJobsKey, 'list'],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) =>
      apiFetch<CursorPage<SavedJob>>(
        pageParam ? `${SAVED_PATH}?cursor=${encodeURIComponent(pageParam)}` : SAVED_PATH,
        { signal },
      ),
    getNextPageParam: (last) => last.nextCursor,
  });
}

/** Why a post is reported (TrustService.REASONS). */
export const REPORT_REASONS = ['ASKED_FOR_MONEY', 'FAKE_JOB', 'HARASSMENT', 'OTHER'] as const;
export type ReportReason = (typeof REPORT_REASONS)[number];

/** What can be reported: a job post (M3-6), or a chat message by the person who got it (M3-4). */
export type ReportSubject = 'JOB' | 'MESSAGE';

/**
 * A report to the admins, for any signed-in user, through TrustController. 409 report.duplicate (or
 * report.message-duplicate) for a second report of the same thing, 429 report.limit after too many reports in a day,
 * 400 report.own-post or report.own-message for one's own.
 */
export function useReport(subjectType: ReportSubject, subjectId: string) {
  return useMutation({
    mutationFn: ({ reason, details }: { reason: ReportReason; details: string | null }) =>
      apiFetch<{ received: boolean }>('/api/v1/reports', {
        method: 'POST',
        body: { subjectType, subjectId, reason, details },
      }),
  });
}

/** "Report this post" (M3-6). */
export function useReportPost(jobId: string) {
  return useReport('JOB', jobId);
}
