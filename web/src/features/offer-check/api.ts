import { useMutation, useQuery } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';

const path = '/api/v1/seeker/offer-check';

export type Answer = 'I_PAY' | 'COMPANY_PAYS' | 'UNSURE';
type Reason = 'UPFRONT' | 'COST' | 'CREDENTIALS' | 'EASY_MONEY' | 'PRESSURE' | 'OFF_PLATFORM' | 'OVERSEAS';
export type Assessment = {
  risk: 'HIGH' | 'MEDIUM' | 'LOW' | 'UNCLEAR';
  aiUsed: boolean;
  evidence: { reason: Reason; quote: string }[];
  example: string | null;
  askPayment: boolean;
  answer: Answer | null;
};

export function useOfferSettings() {
  return useQuery({
    queryKey: ['offer-check', 'settings'],
    queryFn: ({ signal }) => apiFetch<{ aiEnabled: boolean; maxLength: number }>(path + '/settings', { signal }),
  });
}

export function useOfferCheck() {
  return useMutation({
    mutationFn: (body: { text: string; answer: Answer | null; useAi: boolean }) =>
      apiFetch<Assessment>(path, { method: 'POST', body }),
    retry: false,
    gcTime: 0,
  });
}
