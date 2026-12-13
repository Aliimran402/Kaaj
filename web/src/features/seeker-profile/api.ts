import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { ApiError, apiFetch } from '../../lib/api';
import { feedKey } from '../feed/api';
import type { Occupation, SeekerProfile, SeekerProfileInput, SkillSuggestion } from './types';

// Controller (browser): the seeker's own profile, through SeekerProfileController, and the shared occupation and
// skill lists, through TaxonomyController. Pages call these hooks; they never call the server themselves.

const PATH = '/api/v1/seeker/profile';
export const seekerProfileKey = ['seeker-profile'] as const;

async function fetchProfile(signal: AbortSignal): Promise<SeekerProfile | null> {
  try {
    return await apiFetch<SeekerProfile>(PATH, { signal });
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return null; // no profile saved yet
    throw error;
  }
}

/**
 * The signed-in seeker's profile, or null before they save the form the first time. Pages anyone can open (job
 * search, a job post) pass enabled: false for everyone but job seekers.
 */
export function useSeekerProfile({ enabled = true }: { enabled?: boolean } = {}) {
  return useQuery({ queryKey: seekerProfileKey, queryFn: ({ signal }) => fetchProfile(signal), enabled });
}

function useKeepProfile() {
  const queryClient = useQueryClient();
  return (profile: SeekerProfile) => queryClient.setQueryData(seekerProfileKey, profile);
}

/** PUT: creates the profile the first time, replaces it after that. "Jobs for you" (M3-1) follows the profile. */
export function useSaveSeekerProfile() {
  const keep = useKeepProfile();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: SeekerProfileInput) => apiFetch<SeekerProfile>(PATH, { method: 'PUT', body: input }),
    onSuccess: (profile) => {
      keep(profile);
      void queryClient.invalidateQueries({ queryKey: feedKey });
    },
  });
}

export function useUploadPhoto() {
  const keep = useKeepProfile();
  return useMutation({
    mutationFn: (file: Blob) => {
      const form = new FormData();
      form.append('file', file, file instanceof File ? file.name : 'photo.jpg');
      return apiFetch<SeekerProfile>(`${PATH}/photo`, { method: 'POST', body: form });
    },
    onSuccess: keep,
  });
}

export function useRemovePhoto() {
  const keep = useKeepProfile();
  return useMutation({
    mutationFn: () => apiFetch<SeekerProfile>(`${PATH}/photo`, { method: 'DELETE' }),
    onSuccess: keep,
  });
}

const HOUR = 60 * 60 * 1000;

/** Every occupation Kaaj knows (about 40), for the pickers. */
export function useOccupations() {
  return useQuery({
    queryKey: ['taxonomy', 'occupations'],
    queryFn: ({ signal }) => apiFetch<Occupation[]>('/api/v1/taxonomy/occupations', { signal }),
    staleTime: HOUR,
  });
}

/** Every suggested skill, with the occupations each one goes with. */
export function useSkillSuggestions() {
  return useQuery({
    queryKey: ['taxonomy', 'skills'],
    queryFn: ({ signal }) => apiFetch<SkillSuggestion[]>('/api/v1/taxonomy/skills', { signal }),
    staleTime: HOUR,
  });
}

/** An occupation code as a name in the current language ("driver" → "ড্রাইভার"); the code until the list loads. */
export function useOccupationName() {
  const { i18n } = useTranslation();
  const { data } = useOccupations();
  const english = i18n.resolvedLanguage === 'en';
  return (code: string) => {
    const occupation = data?.find((item) => item.code === code);
    if (!occupation) return code;
    return english ? occupation.en : occupation.bn;
  };
}
