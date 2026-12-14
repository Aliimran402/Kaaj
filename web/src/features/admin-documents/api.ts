import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type { AdminDocument, DocumentDecision, DocumentStatus, QueueStatus } from '../documents/types';

// Controller (browser): the admin's quick look at job seekers' documents, through AdminDocumentController.

const PATH = '/api/v1/admin/documents';
export const adminDocumentsKey = ['admin-documents'] as const;

/** While the page is open it asks again this often, so new uploads appear without a reload. */
export const QUEUE_REFRESH_MS = 15_000;
// Also ask again on every visit: a list from 30 seconds ago (the app's default) may miss an upload.
const live = { staleTime: 0, refetchInterval: QUEUE_REFRESH_MS } as const;

/** One tab of the queue, oldest upload first, 20 at a time ("Show more" loads the next page). */
export function useDocumentQueue(status: QueueStatus) {
  return useInfiniteQuery({
    ...live,
    queryKey: [...adminDocumentsKey, 'queue', status],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const params = new URLSearchParams({ status, size: '20' });
      if (pageParam) params.set('cursor', pageParam);
      return apiFetch<{ items: AdminDocument[]; nextCursor: string | null }>(`${PATH}?${params}`, { signal });
    },
    getNextPageParam: (last) => last.nextCursor,
  });
}

/** How many documents each status has, for the tab labels. */
export function useDocumentCounts() {
  return useQuery({
    ...live,
    queryKey: [...adminDocumentsKey, 'counts'],
    queryFn: ({ signal }) => apiFetch<Record<DocumentStatus, number>>(`${PATH}/counts`, { signal }),
  });
}

/** VERIFIED (with what it proves and its last valid day) or REJECTED (with the note the job seeker sees). */
export function useDocumentDecision(onDecision: (result: AdminDocument) => void) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...decision }: DocumentDecision & { id: string }) =>
      apiFetch<AdminDocument>(`${PATH}/${id}/decision`, { method: 'POST', body: decision }),
    onSuccess: (result) => {
      onDecision(result);
      return queryClient.invalidateQueries({ queryKey: adminDocumentsKey });
    },
  });
}
