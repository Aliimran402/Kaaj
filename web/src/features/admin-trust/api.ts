import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type { CaseDecision } from '../../lib/trust';
import type { CursorPage } from '../employer-profile/types';
import type { CaseDetail, CaseStatus, CaseSummary } from './types';

// Controller (browser): the admin's moderation queue and decisions (M3-6), through TrustController.

const PATH = '/api/v1/admin/cases';
export const adminCasesKey = ['admin-cases'] as const;

/** One tab of the queue, 20 at a time: open cases most reported first, then oldest; decided ones newest first. */
export function useCases(status: CaseStatus) {
  return useInfiniteQuery({
    queryKey: [...adminCasesKey, 'list', status],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams({ status });
      if (pageParam) params.set('cursor', pageParam);
      return apiFetch<CursorPage<CaseSummary>>(`${PATH}?${params}`, { signal });
    },
    getNextPageParam: (last) => last.nextCursor,
  });
}

/** How many cases each tab has. */
export function useCaseCounts() {
  return useQuery({
    queryKey: [...adminCasesKey, 'counts'],
    queryFn: ({ signal }) => apiFetch<Record<CaseStatus, number>>(`${PATH}/counts`, { signal }),
  });
}

/** One case: the post, the employer, the rule findings, the AI check and the reports. */
export function useCase(id: string | null) {
  return useQuery({
    queryKey: [...adminCasesKey, 'one', id],
    queryFn: ({ signal }) => apiFetch<CaseDetail>(`${PATH}/${id}`, { signal }),
    enabled: Boolean(id),
  });
}

/** REMOVE_POST, SUSPEND_EMPLOYER or DISMISS, each with a note. 409 case.closed if another admin decided first. */
export function useCaseDecision() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, decision, note }: { id: string; decision: CaseDecision; note: string }) =>
      apiFetch<CaseDetail>(`${PATH}/${id}/decision`, { method: 'POST', body: { decision, note } }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: adminCasesKey }),
  });
}
