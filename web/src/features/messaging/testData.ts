import { shortlisted } from '../applications/testData';
import type { Conversation, Message, Notification } from './types';

// Test data for messages and notifications (made-up people and businesses).

export const CHAT_ID = '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5d01';

/** Rakib's chat with Karim Transport about the pickup driver post, as Rakib sees it. */
export const chatWithKarim: Conversation = {
  id: CHAT_ID,
  applicationId: shortlisted.id,
  jobId: shortlisted.job!.id,
  jobTitleBn: 'পিকআপ ড্রাইভার',
  jobTitleEn: 'Pickup driver',
  otherName: 'Karim Transport',
  otherRole: 'EMPLOYER',
  status: 'SHORTLISTED',
  open: true,
  lastMessage: 'Bring your licence',
  lastMine: false,
  lastAt: '2026-12-03T05:00:00Z',
  unread: 2,
};

export const messages: Message[] = [
  { id: 'm1', body: 'Come on Sunday 10 am. Call … or …', mine: false, masked: true, removed: false, at: '2026-12-03T04:59:00Z' },
  { id: 'm2', body: 'Bring your licence', mine: false, masked: false, removed: false, at: '2026-12-03T05:00:00Z' },
];

const base = { read: false, at: '2026-12-03T05:00:00Z' };
const job = { jobId: shortlisted.job!.id, jobTitleBn: 'পিকআপ ড্রাইভার', jobTitleEn: 'Pickup driver' };

/** One notification of every type. */
export const everyNotification: Notification[] = [
  { ...base, id: 'n1', type: 'MESSAGE', link: `/messages/${CHAT_ID}`,
    params: { conversationId: CHAT_ID, name: 'Karim Transport', preview: 'Bring your licence', count: 2, ...job } },
  { ...base, id: 'n2', type: 'APPLICATION_STATUS', link: `/messages/${CHAT_ID}`,
    params: { ...job, status: 'SHORTLISTED', employerName: 'Karim Transport' } },
  { ...base, id: 'n3', type: 'JOB_MATCH', link: `/jobs/${job.jobId}`,
    params: { ...job, employerName: 'Karim Transport', areaName: 'Tongi', remote: false, km: 2.2 } },
  { ...base, id: 'n4', type: 'JOB_REMOVED', link: '/seeker/applications', params: { ...job } },
  { ...base, id: 'n5', type: 'APPLICATION_RECEIVED', link: `/employer/jobs/${job.jobId}/applicants`,
    params: { ...job, name: 'Md. Rakib Hasan', count: 3 } },
  { ...base, id: 'n6', type: 'APPLICATION_WITHDRAWN', link: `/employer/jobs/${job.jobId}/applicants`,
    params: { ...job, name: 'Sumi Akter' } },
  { ...base, id: 'n7', type: 'DOCUMENT_EXPIRING', link: '/seeker/documents',
    params: { documentId: 'd1', codes: ['DRIVING_LIGHT'], expiresOn: '2027-01-10' } },
  { ...base, id: 'n8', type: 'EMPLOYER_VERIFIED', link: '/employer/jobs', params: {} },
  { ...base, id: 'n9', type: 'EMPLOYER_REJECTED', link: '/employer/profile', read: true,
    params: { reason: 'The trade licence is unreadable' } },
];
