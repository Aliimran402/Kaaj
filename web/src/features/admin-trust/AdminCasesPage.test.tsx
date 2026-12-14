import { screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { adminUser } from '../employer-profile/testData';
import type { CaseDetail, CaseSummary } from './types';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

// Made-up post, employer and reports
const CASE_ID = '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7a01';
const JOB_ID = '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7b01';

const summary: CaseSummary = {
  id: CASE_ID,
  subjectType: 'JOB',
  subjectId: JOB_ID,
  source: 'SCREENING',
  screening: 'BLOCK',
  reportCount: 2,
  status: 'OPEN',
  decision: null,
  jobTitleBn: 'ডেলিভারি রাইডার',
  jobTitleEn: 'Delivery rider',
  employerName: 'Fast Parcel',
  jobStatus: 'BLOCKED',
  codes: ['money-request'],
  createdAt: '2026-12-10T08:00:00Z',
  decidedAt: null,
  messagePreview: null,
};

const detail: CaseDetail = {
  id: CASE_ID,
  subjectType: 'JOB',
  subjectId: JOB_ID,
  source: 'SCREENING',
  screening: 'BLOCK',
  reportCount: 2,
  status: 'OPEN',
  decision: null,
  note: null,
  createdAt: '2026-12-10T08:00:00Z',
  decidedAt: null,
  findings: [{ kind: 'BLOCK', code: 'money-request', quote: 'registration fee' }],
  aiAssessment: {
    risk: 'HIGH',
    asksApplicantsForMoney: true,
    movesContactOffPlatform: false,
    overseasJob: false,
    licenceNumber: null,
    redFlags: ['Tk 1500'],
    reasonForModerator: 'Applicants must pay before starting.',
  },
  job: {
    id: JOB_ID,
    titleBn: 'ডেলিভারি রাইডার',
    titleEn: 'Delivery rider',
    descriptionBn: 'যোগদানের আগে ১৫০০ টাকা রেজিস্ট্রেশন ফি দিতে হবে।',
    descriptionEn: 'Pay a registration fee of Tk 1500 before joining.',
    wageMin: 600,
    wageMax: 600,
    wagePeriod: 'DAILY',
    hours: '09:00-17:00',
    areaName: 'Mirpur',
    status: 'BLOCKED',
    statusReason: 'SCREENING_BLOCKED',
  },
  employer: { id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7c01', name: 'Fast Parcel', verified: false, ownerEmail: 'owner@example.com', ownerActive: true },
  reports: [{ reason: 'ASKED_FOR_MONEY', details: 'They wanted money on bKash.', createdAt: '2026-12-10T09:00:00Z' }],
  message: null,
};

// A chat message a job seeker reported (made-up people)
const MESSAGE_CASE_ID = '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7a02';
const MESSAGE_ID = '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f7d01';

const messageSummary: CaseSummary = {
  ...summary,
  id: MESSAGE_CASE_ID,
  subjectType: 'MESSAGE',
  subjectId: MESSAGE_ID,
  source: 'REPORT',
  screening: null,
  reportCount: 1,
  employerName: null,
  jobStatus: null,
  codes: ['money-request'],
  messagePreview: 'Send Tk 500 for the uniform first',
};

const messageDetail: CaseDetail = {
  ...detail,
  id: MESSAGE_CASE_ID,
  subjectType: 'MESSAGE',
  subjectId: MESSAGE_ID,
  source: 'REPORT',
  screening: null,
  reportCount: 1,
  findings: [{ kind: 'BLOCK', code: 'money-request', quote: 'Tk 500' }],
  aiAssessment: null,
  job: null,
  employer: null,
  reports: [{ reason: 'ASKED_FOR_MONEY', details: null, createdAt: '2026-12-10T09:30:00Z' }],
  message: {
    id: MESSAGE_ID,
    body: 'Send Tk 500 for the uniform first',
    masked: false,
    removed: false,
    createdAt: '2026-12-10T09:00:00Z',
    sender: { userId: 'u-employer', email: 'owner@example.com', role: 'EMPLOYER', active: true },
    recipient: { userId: 'u-seeker', email: 'rakib@example.com', role: 'SEEKER', active: true },
    jobTitleBn: 'ডেলিভারি রাইডার',
    jobTitleEn: 'Delivery rider',
    before: [
      { fromSender: true, body: 'You are shortlisted', removed: false, createdAt: '2026-12-10T08:50:00Z' },
      { fromSender: false, body: 'Thank you, when do I start?', removed: false, createdAt: '2026-12-10T08:55:00Z' },
    ],
  },
};

const DECISION = `POST /api/v1/admin/cases/${CASE_ID}/decision`;

function api() {
  return mockApi({
    'GET /api/v1/me': { status: 200, body: adminUser },
    'GET /api/v1/admin/cases?status=OPEN': { status: 200, body: { items: [summary], nextCursor: null } },
    'GET /api/v1/admin/cases?status=REMOVED': { status: 200, body: { items: [], nextCursor: null } },
    'GET /api/v1/admin/cases/counts': { status: 200, body: { OPEN: 1, REMOVED: 4, DISMISSED: 0 } },
    [`GET /api/v1/admin/cases/${CASE_ID}`]: { status: 200, body: detail },
    [DECISION]: (body) => ({ status: 200, body: { ...detail, status: 'REMOVED', ...(body as object) } }),
  });
}

describe('AdminCasesPage', () => {
  it('lists open cases, most reported first, with their red flags', async () => {
    api();
    const { user } = renderApp('/admin/cases');

    expect(await screen.findByRole('heading', { level: 1, name: 'Moderation' })).toBeInTheDocument();
    const row = await screen.findByRole('button', { name: /Delivery rider/ });
    expect(within(row).getByText('Fast Parcel')).toBeInTheDocument();
    expect(within(row).getByText('Blocked by rules')).toBeInTheDocument();
    expect(within(row).getByText('2 reports')).toBeInTheDocument();
    expect(within(row).getByText('Asks for money')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Removed \(4\)/ })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Removed/ }));
    expect(await screen.findByText('Nothing here.')).toBeInTheDocument();
  });

  it('shows the post with the red flags highlighted, the AI check, the reports and the employer', async () => {
    api();
    const { user } = renderApp('/admin/cases');

    await user.click(await screen.findByRole('button', { name: /Delivery rider/ }));

    expect(await screen.findByRole('heading', { level: 2, name: 'Delivery rider' })).toBeInTheDocument();
    const marks = document.querySelectorAll('mark');
    expect([...marks].map((mark) => mark.textContent)).toEqual(['registration fee', 'Tk 1500']);
    expect(screen.getByText(/Job seekers must never be asked to pay/)).toBeInTheDocument();
    expect(screen.getByText('High')).toBeInTheDocument();
    expect(screen.getByText('Applicants must pay before starting.')).toBeInTheDocument();
    expect(screen.getByText('They wanted money on bKash.')).toBeInTheDocument();
    expect(screen.getByText('owner@example.com')).toBeInTheDocument();
    expect(screen.getByText('Active')).toBeInTheDocument();
  });

  it('needs a note for every decision, then sends it', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = api();
    const { user } = renderApp('/admin/cases');

    await user.click(await screen.findByRole('button', { name: /Delivery rider/ }));
    await user.click(await screen.findByRole('button', { name: 'Dismiss: the post is fine' }));
    expect(screen.getByText('Write a short note (at least 3 characters).')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await user.type(screen.getByLabelText('Note'), 'Asks applicants for a registration fee.');
    await user.click(screen.getByRole('button', { name: 'Remove the post' }));

    expect(await screen.findByText('The post is removed.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      decision: 'REMOVE_POST',
      note: 'Asks applicants for a registration fee.',
    });
  });

  it('shows a reported chat message with the chat before it, and offers the message decisions', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const decision = `POST /api/v1/admin/cases/${MESSAGE_CASE_ID}/decision`;
    const { calls } = mockApi({
      'GET /api/v1/me': { status: 200, body: adminUser },
      'GET /api/v1/admin/cases?status=OPEN': { status: 200, body: { items: [messageSummary], nextCursor: null } },
      'GET /api/v1/admin/cases/counts': { status: 200, body: { OPEN: 1, REMOVED: 0, DISMISSED: 0 } },
      [`GET /api/v1/admin/cases/${MESSAGE_CASE_ID}`]: { status: 200, body: messageDetail },
      [decision]: (body) => ({ status: 200, body: { ...messageDetail, status: 'REMOVED', ...(body as object) } }),
    });
    const { user } = renderApp('/admin/cases');

    const row = await screen.findByRole('button', { name: /Send Tk 500 for the uniform first/ });
    expect(within(row).getByText('Chat message')).toBeInTheDocument();
    expect(within(row).getByText('Chat about: Delivery rider')).toBeInTheDocument();
    await user.click(row);

    expect(await screen.findByRole('heading', { level: 2, name: 'Reported chat message' })).toBeInTheDocument();
    expect([...document.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual(['Tk 500']);
    expect(screen.getByText('You are shortlisted')).toBeInTheDocument();
    expect(screen.getByText('Thank you, when do I start?')).toBeInTheDocument();
    expect(screen.getByText('owner@example.com')).toBeInTheDocument();
    expect(screen.getByText('rakib@example.com')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Automatic check (AI)' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Remove the post' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Remove the message' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Dismiss: the message is fine' })).toBeInTheDocument();

    await user.type(screen.getByLabelText('Note'), 'Asked the applicant for money.');
    await user.click(screen.getByRole('button', { name: 'Remove and suspend the sender' }));
    expect(await screen.findByText('The message is removed and the sender is suspended.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      decision: 'SUSPEND_SENDER',
      note: 'Asked the applicant for money.',
    });
  });
});
