import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { apiFetch } from '../../lib/api';
import type { CursorPage } from '../employer-profile/types';
import type { Conversation, Message, MessagesPage, Notification, UnreadCounts } from './types';

// Controller (browser): chat and notifications (M3-4), through ConversationController, NotificationController and the
// live stream of LiveEventsController. Pages call these hooks; they never call the server themselves.

const CHATS = '/api/v1/conversations';
const NOTIFICATIONS = '/api/v1/notifications';
export const conversationsKey = ['conversations'] as const;
export const notificationsKey = ['notifications'] as const;
export const unreadKey = ['unread-counts'] as const;

// ---- counts and the live stream

/** The header badges. Checked every 30 seconds too, in case the live stream is down. */
export function useUnreadCounts(enabled: boolean) {
  return useQuery({
    queryKey: unreadKey,
    queryFn: ({ signal }) => apiFetch<UnreadCounts>(`${NOTIFICATIONS}/unread-count`, { signal }),
    enabled,
    refetchInterval: 30_000,
    retry: false,
  });
}

/**
 * Keeps one Server-Sent Events stream open while someone is signed in. The server only says that something changed
 * (a notification, or a message in a conversation); this reloads the lists that show it. EventSource reconnects by
 * itself after a drop.
 */
export function useLiveEvents(enabled: boolean) {
  const queryClient = useQueryClient();
  useEffect(() => {
    if (!enabled || typeof EventSource === 'undefined') return;
    const source = new EventSource('/api/v1/events', { withCredentials: true });
    const onNotification = () => {
      void queryClient.invalidateQueries({ queryKey: unreadKey });
      void queryClient.invalidateQueries({ queryKey: notificationsKey });
      // A shortlist opens a chat and a decline or withdrawal closes one: the conversations follow.
      void queryClient.invalidateQueries({ queryKey: conversationsKey });
    };
    const onMessage = (event: MessageEvent<string>) => {
      void queryClient.invalidateQueries({ queryKey: unreadKey });
      void queryClient.invalidateQueries({ queryKey: [...conversationsKey, 'list'] });
      const conversationId = readConversationId(event.data);
      if (conversationId) void queryClient.invalidateQueries({ queryKey: [...conversationsKey, conversationId] });
    };
    source.addEventListener('notification', onNotification);
    source.addEventListener('message', onMessage);
    return () => source.close();
  }, [enabled, queryClient]);
}

function readConversationId(data: string): string | null {
  try {
    const parsed = JSON.parse(data) as { conversationId?: unknown };
    return typeof parsed.conversationId === 'string' ? parsed.conversationId : null;
  } catch {
    return null;
  }
}

// ---- notifications

/** The latest first, 20 at a time. */
export function useNotifications() {
  return useInfiniteQuery({
    queryKey: [...notificationsKey, 'list'],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) =>
      apiFetch<CursorPage<Notification>>(pageParam ? `${NOTIFICATIONS}?cursor=${pageParam}` : NOTIFICATIONS, { signal }),
    getNextPageParam: (last) => last.nextCursor,
  });
}

function useRefreshNotifications() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: notificationsKey });
    void queryClient.invalidateQueries({ queryKey: unreadKey });
  };
}

export function useReadNotification() {
  const refresh = useRefreshNotifications();
  return useMutation({
    mutationFn: (id: string) => apiFetch<void>(`${NOTIFICATIONS}/${id}/read`, { method: 'POST' }),
    onSuccess: refresh,
  });
}

export function useReadAllNotifications() {
  const refresh = useRefreshNotifications();
  return useMutation({
    mutationFn: () => apiFetch<void>(`${NOTIFICATIONS}/read-all`, { method: 'POST' }),
    onSuccess: refresh,
  });
}

// ---- conversations

/** My conversations, the latest message first. */
export function useConversations() {
  return useQuery({
    queryKey: [...conversationsKey, 'list'],
    queryFn: ({ signal }) => apiFetch<Conversation[]>(CHATS, { signal }),
  });
}

export function useConversation(id: string | undefined) {
  return useQuery({
    queryKey: [...conversationsKey, id, 'one'],
    queryFn: ({ signal }) => apiFetch<Conversation>(`${CHATS}/${id}`, { signal }),
    enabled: Boolean(id),
  });
}

/** The latest 50 messages, oldest first; fetchNextPage loads older ones (shown above). */
export function useMessages(id: string | undefined) {
  return useInfiniteQuery({
    queryKey: [...conversationsKey, id, 'messages'],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) =>
      apiFetch<MessagesPage>(pageParam ? `${CHATS}/${id}/messages?cursor=${pageParam}` : `${CHATS}/${id}/messages`, {
        signal,
      }),
    getNextPageParam: (last) => last.olderCursor,
    enabled: Boolean(id),
  });
}

/** The application's conversation, made on the server if needed (from the shortlist on). */
export function useOpenConversation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (applicationId: string) => apiFetch<Conversation>(CHATS, { method: 'POST', body: { applicationId } }),
    onSuccess: (conversation) => {
      queryClient.setQueryData([...conversationsKey, conversation.id, 'one'], conversation);
      void queryClient.invalidateQueries({ queryKey: [...conversationsKey, 'list'] });
    },
  });
}

export function useSendMessage(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (body: string) => apiFetch<Message>(`${CHATS}/${id}/messages`, { method: 'POST', body: { body } }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: [...conversationsKey, id, 'messages'] });
      void queryClient.invalidateQueries({ queryKey: [...conversationsKey, 'list'] });
    },
  });
}

/** Everything in the conversation is read now, and its message notification too. */
export function useReadConversation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => apiFetch<void>(`${CHATS}/${id}/read`, { method: 'POST' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: unreadKey });
      void queryClient.invalidateQueries({ queryKey: [...conversationsKey, 'list'] });
      void queryClient.invalidateQueries({ queryKey: notificationsKey });
    },
  });
}
