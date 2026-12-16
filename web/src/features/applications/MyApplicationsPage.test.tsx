import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { TAXONOMY } from '../employer-jobs/testData';
import { counts, shortlisted, withdrawn } from './testData';
import type { MyApplication } from './types';

const SEEKER = { 'GET /api/v1/me': { status: 200, body: seeker } };

describe('MyApplicationsPage', () => {
  it('links hired workers to the business they can review', async () => {
    const hired: MyApplication = { ...shortlisted, status: 'HIRED', canWithdraw: false };
    mockApi({
      ...TAXONOMY,
      ...SEEKER,
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts({ HIRED: 1 }) },
      'GET /api/v1/seeker/applications': { status: 200, body: { items: [hired], nextCursor: null } },
    });
    renderApp('/seeker/applications?group=HIRED');
    expect(await screen.findByRole('link', { name: 'Review this business' }))
      .toHaveAttribute('href', `/businesses/${hired.job?.employerId}`);
  });

  it('shows each application with the road so far and the employer’s message', async () => {
    mockApi({
      ...TAXONOMY,
      ...SEEKER,
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts({ SHORTLISTED: 1, WITHDRAWN: 2, HIRED: 1 }) },
      'GET /api/v1/seeker/applications?group=ACTIVE': { status: 200, body: { items: [shortlisted], nextCursor: null } },
    });
    const { user } = renderApp('/seeker/applications');

    expect(await screen.findByRole('heading', { level: 1, name: 'My applications' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Pickup driver' })).toHaveAttribute('href', `/jobs/${shortlisted.job?.id}`);
    expect(screen.getByText('Karim Transport')).toBeInTheDocument();
    expect(screen.getByText("You're on the shortlist! The employer may contact you soon.")).toBeInTheDocument();
    expect(screen.getByText('Interview on Sunday, 10 am, at our Tongi office')).toBeInTheDocument();
    // The tracker: three steps done, two to go
    const tracker = within(screen.getByRole('list', { name: 'Application progress' }));
    expect(tracker.getAllByText('(done)')).toHaveLength(3);
    expect(tracker.getAllByText('(not yet)')).toHaveLength(2);
    // The tabs count by status
    expect(await screen.findByRole('tab', { name: 'In progress (1)' })).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tab', { name: 'All (4)' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Show every step' }));
    expect(screen.getAllByText('Viewed').length).toBeGreaterThan(1);
  });

  it('withdraws only after the job seeker confirms', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    let current = shortlisted;
    const { calls } = mockApi({
      ...TAXONOMY,
      ...SEEKER,
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts({ SHORTLISTED: 1 }) },
      'GET /api/v1/seeker/applications': () => ({ status: 200, body: { items: [current], nextCursor: null } }),
      [`POST /api/v1/seeker/applications/${shortlisted.id}/withdraw`]: () => {
        current = withdrawn;
        return { status: 200, body: withdrawn };
      },
    });
    const { user } = renderApp('/seeker/applications?tab=ALL');

    await user.click(await screen.findByRole('button', { name: 'Withdraw' }));
    await user.click(screen.getByRole('button', { name: 'No, keep it' }));
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Withdraw' }));
    await user.click(screen.getByRole('button', { name: 'Yes, withdraw' }));
    expect(await screen.findByText('You withdrew this application.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Apply again' })).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.url).toBe(`/api/v1/seeker/applications/${shortlisted.id}/withdraw`);
  });

  it('says where a withdrawn application went when it leaves the "In progress" tab', async () => {
    let active = [shortlisted];
    mockApi({
      ...TAXONOMY,
      ...SEEKER,
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts({ SHORTLISTED: 1 }) },
      'GET /api/v1/seeker/applications': () => ({ status: 200, body: { items: active, nextCursor: null } }),
      [`POST /api/v1/seeker/applications/${shortlisted.id}/withdraw`]: () => {
        active = [];
        return { status: 200, body: withdrawn };
      },
    });
    const { user } = renderApp('/seeker/applications');

    await user.click(await screen.findByRole('button', { name: 'Withdraw' }));
    await user.click(screen.getByRole('button', { name: 'Yes, withdraw' }));
    expect(await screen.findByText('Application withdrawn. You can find it under "Withdrawn".')).toBeInTheDocument();
  });

  it('shows the interview’s day, time and place, and other jobs after a "not selected"', async () => {
    const interview = { date: '2026-12-15', time: '10:30', place: 'Karim Transport, Tongi' };
    const interviewed: MyApplication = {
      ...shortlisted,
      status: 'INTERVIEWED',
      steps: [...shortlisted.steps, { status: 'INTERVIEWED', at: '2026-12-04T04:00:00Z', note: null, interview }],
    };
    const declined: MyApplication = {
      ...shortlisted,
      id: '0193c8b4-2c3d-7e4f-9a0b-1c2d3e4f5c02',
      status: 'NOT_SELECTED',
      steps: [...shortlisted.steps, { status: 'NOT_SELECTED', at: '2026-12-05T04:00:00Z', note: null }],
      canWithdraw: false,
    };
    mockApi({
      ...TAXONOMY,
      ...SEEKER,
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts({ INTERVIEWED: 1, NOT_SELECTED: 1 }) },
      'GET /api/v1/seeker/applications': { status: 200, body: { items: [interviewed, declined], nextCursor: null } },
    });
    renderApp('/seeker/applications?tab=ALL');

    expect(await screen.findByText("You're called for an interview. The day, time and place are below.")).toBeInTheDocument();
    expect(screen.getByText('Interview: 15 Dec 2026, 10:30 AM')).toBeInTheDocument();
    expect(screen.getByText('Karim Transport, Tongi')).toBeInTheDocument();
    expect(screen.getByText(/The employer chose someone else this time/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'See jobs for you' })).toHaveAttribute('href', '/');
  });

  it('invites a job seeker with no applications to find jobs', async () => {
    mockApi({
      ...SEEKER,
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts() },
      'GET /api/v1/seeker/applications': { status: 200, body: { items: [], nextCursor: null } },
    });
    renderApp('/seeker/applications?tab=ALL');
    expect(await screen.findByRole('heading', { name: "You haven't applied to any job yet" })).toBeInTheDocument();
    expect(within(screen.getByRole('main')).getByRole('link', { name: 'Find jobs' })).toHaveAttribute('href', '/jobs');
  });

  it('speaks Bangla', async () => {
    const i18n = (await import('../../i18n')).default;
    await i18n.changeLanguage('bn');
    mockApi({
      ...TAXONOMY,
      ...SEEKER,
      'GET /api/v1/seeker/applications/counts': { status: 200, body: counts({ SHORTLISTED: 1 }) },
      'GET /api/v1/seeker/applications': { status: 200, body: { items: [shortlisted], nextCursor: null } },
    });
    renderApp('/seeker/applications');
    expect(await screen.findByRole('link', { name: 'পিকআপ ড্রাইভার' })).toBeInTheDocument();
    expect(await screen.findByRole('tab', { name: 'চলমান (১)' })).toBeInTheDocument();
  });
});
