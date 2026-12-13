import { useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type { FeedPage } from './types';

// Controller (browser): "Jobs for you" (M3-1), through RecommendationController. Saving the profile refreshes the
// feed too (useSaveSeekerProfile), because the order follows the profile.

const PATH = '/api/v1/seeker/recommendations';
export const feedKey = ['feed'] as const;

/**
 * The signed-in job seeker's feed, 20 posts a page. The first page is ranked afresh; "Show more" continues the same
 * ranking (the server keeps it for 10 minutes).
 */
export function useFeed() {
  return useInfiniteQuery({
    queryKey: feedKey,
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) =>
      apiFetch<FeedPage>(pageParam ? `${PATH}?cursor=${encodeURIComponent(pageParam)}` : PATH, { signal }),
    getNextPageParam: (last) => last.nextCursor,
  });
}

/** How far the job seeker will travel to work, 1 to 100 km; the feed is ranked again for it. */
export function useSetRadius() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (radiusKm: number) =>
      apiFetch<{ radiusKm: number }>(`${PATH}/radius`, { method: 'PUT', body: { radiusKm } }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: feedKey }),
  });
}
