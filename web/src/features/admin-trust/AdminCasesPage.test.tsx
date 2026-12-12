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
});
