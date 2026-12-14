import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef } from 'react';
import { apiFetch } from '../../lib/api';
import type { CredentialBadge, DocumentType, SeekerDocument } from './types';

// Controller (browser): the job seeker's licences and certificates, through SeekerDocumentController.
// Pages call these hooks; they never call the server themselves.

const PATH = '/api/v1/seeker/documents';
export const documentsKey = ['seeker-documents'] as const;
export const badgesKey = ['seeker-documents', 'badges'] as const;

/** How often the list asks again while a document is being checked (the check takes a few seconds). */
export const CHECK_POLL_MS = 2000;

/** The person's documents, newest first. Asks again every 2 s while one is being checked. */
export function useMyDocuments() {
  return useQuery({
    queryKey: documentsKey,
    queryFn: ({ signal }) => apiFetch<SeekerDocument[]>(PATH, { signal }),
    refetchInterval: (query) => (query.state.data?.some((doc) => doc.status === 'PENDING') ? CHECK_POLL_MS : false),
  });
}

/** The "Verified Skill/Licence" badges, for the profile page. Always fresh: a check may have just finished. */
export function useMyBadges() {
  return useQuery({
    queryKey: badgesKey,
    queryFn: ({ signal }) => apiFetch<CredentialBadge[]>(`${PATH}/badges`, { signal }),
    staleTime: 0,
  });
}

function useRefreshDocuments() {
  const queryClient = useQueryClient();
  return () => queryClient.invalidateQueries({ queryKey: documentsKey });
}

/**
 * One Idempotency-Key per upload until it succeeds (and per document type or document): sending again after a lost
 * answer (a bad connection) gets the document the first try made, never a second one.
 */
function useUploadKey() {
  const key = useRef<{ for: string; value: string } | null>(null);
  return {
    for(target: string) {
      if (key.current?.for !== target) key.current = { for: target, value: crypto.randomUUID() };
      return key.current.value;
    },
    done() {
      key.current = null;
    },
  };
}

/** Uploads a licence or certificate: 202, then the list polls until the check is done. */
export function useUploadDocument() {
  const refresh = useRefreshDocuments();
  const key = useUploadKey();
  return useMutation({
    mutationFn: ({ type, file }: { type: DocumentType; file: File }) => {
      const form = new FormData();
      form.append('type', type);
      form.append('file', file);
      return apiFetch<SeekerDocument>(PATH, {
        method: 'POST',
        body: form,
        headers: { 'Idempotency-Key': key.for(type) },
      });
    },
    onSuccess: () => {
      key.done();
      return refresh();
    },
  });
}

/** A new photo for a document that needs a look: it is checked again from the start. */
export function useRetakeDocument() {
  const refresh = useRefreshDocuments();
  const key = useUploadKey();
  return useMutation({
    mutationFn: ({ id, file }: { id: string; file: File }) => {
      const form = new FormData();
      form.append('file', file);
      return apiFetch<SeekerDocument>(`${PATH}/${id}/retake`, {
        method: 'POST',
        body: form,
        headers: { 'Idempotency-Key': key.for(id) },
      });
    },
    onSuccess: () => {
      key.done();
      return refresh();
    },
  });
}

/** Removes a document, its photo and its badge. */
export function useRemoveDocument() {
  const refresh = useRefreshDocuments();
  return useMutation({
    mutationFn: (id: string) => apiFetch<void>(`${PATH}/${id}`, { method: 'DELETE' }),
    onSuccess: refresh,
  });
}
