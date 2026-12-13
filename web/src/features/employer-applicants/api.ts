import { useInfiniteQuery, useQuery } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import { applicantsKey } from '../applications/api';
import type { ApplicationStatus } from '../applications/types';
import type { ApplicantMatch, ApplicantSort, RankedApplicants } from './types';

// Controller (browser): a post's applicants ranked by match (M3-2), through RankedApplicantController. Opening an
// application (it becomes "viewed") and the decisions stay with the hooks in features/applications/api.ts; their
// refreshes (everything under applicantsKey and the post's id) reach these lists too.

/** The post's applicants with these statuses, the best match first (or the earliest first), 20 a page. */
export function useRankedApplicants(jobId: string, statuses: readonly ApplicationStatus[], sort: ApplicantSort) {
  return useInfiniteQuery({
    queryKey: [...applicantsKey, jobId, 'ranked', sort, statuses.join(',')],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams({ sort: sort.toLowerCase() });
      for (const status of statuses) params.append('status', status);
      if (pageParam) params.set('cursor', pageParam);
      return apiFetch<RankedApplicants>(`/api/v1/employer/jobs/${jobId}/applicants?${params.toString()}`, { signal });
    },
    getNextPageParam: (last) => last.nextCursor,
  });
}

/** One applicant's score, reasons and gaps, for the applicant page. Doesn't mark the application viewed. */
export function useApplicantMatch(applicationId: string) {
  return useQuery({
    queryKey: [...applicantsKey, 'match', applicationId],
    queryFn: ({ signal }) =>
      apiFetch<ApplicantMatch>(`/api/v1/employer/applications/${applicationId}/match`, { signal }),
  });
}
