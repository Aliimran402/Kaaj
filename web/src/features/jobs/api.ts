import { useQuery } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type { PublicJob } from '../employer-jobs/types';

// Controller (browser): a live job post as anyone sees it, through PublicJobController (M2-3).
// Job search (M2-1) and applying (M2-2) can add their hooks here.

/** A published post whose time isn't over (its closing date, or 30 days); 404 (ApiError) for anything else. */
export function usePublicJob(id: string | undefined) {
  return useQuery({
    queryKey: ['jobs', 'public', id],
    queryFn: ({ signal }) => apiFetch<PublicJob>(`/api/v1/jobs/${id}`, { signal }),
    enabled: Boolean(id),
  });
}
