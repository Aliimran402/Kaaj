import type { ApplicationStatus } from '../applications/types';

// Model (browser): the JSON of the messaging module (M3-4), as MessagingViews sends it.

/** One conversation about one application. open: messages can be sent; otherwise it is only readable. */
export type Conversation = {
  id: string;
  applicationId: string;
  jobId: string;
  jobTitleBn: string | null;
  jobTitleEn: string | null;
  otherName: string | null;
  otherRole: 'EMPLOYER' | 'SEEKER';
  status: ApplicationStatus;
  open: boolean;
  lastMessage: string | null;
  lastMine: boolean;
  lastAt: string | null;
  unread: number;
};

/**
 * masked: a phone number, e-mail address or chat-app name in it was replaced by "…". removed: an admin took it down
 * after a report (body is then empty).
 */
export type Message = {
  id: string;
  body: string;
  mine: boolean;
  masked: boolean;
  removed: boolean;
  at: string;
};

export type MessagesPage = { items: Message[]; olderCursor: string | null };

export const NOTIFICATION_TYPES = [
  'MESSAGE',
  'APPLICATION_RECEIVED',
  'APPLICATION_WITHDRAWN',
  'APPLICATION_STATUS',
  'JOB_MATCH',
  'JOB_REMOVED',
  'DOCUMENT_EXPIRING',
  'EMPLOYER_VERIFIED',
  'EMPLOYER_REJECTED',
] as const;
export type NotificationType = (typeof NOTIFICATION_TYPES)[number];

/** Values the page puts into a sentence in the reader's language. count: how many times it happened (1 when absent). */
export type NotificationParams = {
  jobId?: string;
  jobTitleBn?: string | null;
  jobTitleEn?: string | null;
  name?: string | null;
  employerName?: string | null;
  status?: ApplicationStatus;
  areaName?: string | null;
  remote?: boolean;
  km?: number | null;
  preview?: string;
  conversationId?: string;
  count?: number;
  /** DOCUMENT_EXPIRING: the DocumentCodes it proves and its last valid day ("2027-01-10"). */
  documentId?: string;
  codes?: string[];
  expiresOn?: string;
  /** EMPLOYER_REJECTED: what the admin wrote. */
  reason?: string | null;
};

export type Notification = {
  id: string;
  type: NotificationType;
  params: NotificationParams;
  link: string | null;
  read: boolean;
  at: string;
};

export type UnreadCounts = { notifications: number; messages: number };

/** The application statuses in which the two sides can message each other. */
export const CHAT_OPEN_STATUSES: readonly ApplicationStatus[] = ['SHORTLISTED', 'INTERVIEWED', 'HIRED'];

export const MAX_MESSAGE_LENGTH = 1000;
