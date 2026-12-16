import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import { useCurrentUser } from '../auth/api';
import type { EmployerKind } from '../employer-profile/types';

export const scores = [1, 2, 3, 4, 5] as const;
export type ReviewInput = { rating: number; comment: string };
export type Review = ReviewInput & { id: string; updatedAt: string };
export type RecentReview = Review & { businessId: string; name: string };
export type BusinessProfile = {
  business: { id: string; name: string; kind: EmployerKind; verified: boolean; createdAt: string | null; verifiedAt: string | null };
  openings: { id: string; titleBn: string; titleEn: string }[];
  rating: { average: number; total: number };
  reviews: Review[];
  hasMore: boolean;
  canReview: boolean;
  ownReview: Review | null;
};

export function useLatestReviews() {
  return useQuery({
    queryKey: ['reviews', 'latest'],
    queryFn: ({ signal }) => apiFetch<RecentReview[]>('/api/v1/reviews/latest', { signal }),
  });
}

export function useBusinessProfile(id: string, page = 0) {
  const { user, isLoading } = useCurrentUser();
  return useQuery({
    queryKey: ['reviews', 'profile', id, user?.id, page],
    enabled: Boolean(id) && !isLoading,
    queryFn: ({ signal }) => apiFetch<BusinessProfile>(
      `/api/v1/businesses/${encodeURIComponent(id)}/reviews?page=${page}`, { signal },
    ),
  });
}

export function useSaveReview(id: string) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: ReviewInput | null) => apiFetch<void>(
      `/api/v1/seeker/businesses/${encodeURIComponent(id)}/review`,
      input ? { method: 'PUT', body: input } : { method: 'DELETE' },
    ),
    onSuccess: () => client.invalidateQueries({ queryKey: ['reviews'] }),
  });
}
