import { useMutation, useQuery } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type { VoiceField, VoiceResult, VoiceSettings } from './types';

// Controller (browser): the AI voice profile (M3-3), through VoiceProfileController. Reading a voice note saves nothing.

const PATH = '/api/v1/seeker/voice-profile';

export function useVoiceSettings() {
  return useQuery({
    queryKey: ['voice-profile', 'settings'],
    queryFn: ({ signal }) => apiFetch<VoiceSettings>(`${PATH}/settings`, { signal }),
    staleTime: 5 * 60 * 1000,
  });
}

/** Sends the words (and, when an AI listens, the recording as WAV) and gets the suggested profile values back. */
export function useReadVoice() {
  return useMutation({
    gcTime: 0,
    retry: false,
    mutationFn: ({ audio, transcript, language, question }: {
      audio: Blob | null; transcript: string; language: 'bn' | 'en'; question?: VoiceField;
    }) => {
      const form = new FormData();
      if (audio) form.append('audio', audio, 'voice.wav');
      if (transcript.trim()) form.append('transcript', transcript.trim());
      form.append('language', language);
      if (question) form.append('question', question);
      return apiFetch<VoiceResult>(PATH, { method: 'POST', body: form });
    },
  });
}
