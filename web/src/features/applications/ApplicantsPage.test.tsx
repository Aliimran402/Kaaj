import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { liveJob, TAXONOMY } from '../employer-jobs/testData';
import { applicant, counts, employerUser, openedApplicant } from './testData';

const EMPLOYER = { 'GET /api/v1/me': { status: 200, body: employerUser } };
const LIST = `/api/v1/employer/jobs/${liveJob.id}/applications`;

describe('ApplicantsPage', () => {
  it('lists the applicants, opens one with the phone number, and records a decision with a note', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = mockApi({
      ...TAXONOMY,
      ...EMPLOYER,
      [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: liveJob },
      [`GET ${LIST}/counts`]: { status: 200, body: counts({ APPLIED: 1, HIRED: 2 }) },
      [`GET ${LIST}`]: { status: 200, body: { items: [applicant], nextCursor: null } },
      [`GET /api/v1/employer/applications/${applicant.id}`]: { status: 200, body: openedApplicant },
      [`POST /api/v1/employer/applications/${applicant.id}/status`]: (body) => ({
        status: 200,
        body: {
          ...openedApplicant,
          status: (body as { status: string }).status,
          allowedDecisions: ['INTERVIEWED', 'HIRED', 'NOT_SELECTED'],
        },
      }),
    });
    const { user } = renderApp(`/employer/jobs/${liveJob.id}/applicants`);

    expect(await screen.findByRole('heading', { level: 1, name: 'Applicants' })).toBeInTheDocument();
    expect(await screen.findByRole('tab', { name: 'To review (1)' })).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByRole('tab', { name: 'Hired (2)' })).toBeInTheDocument();
    expect(calls.find((call) => call.url.startsWith(`${LIST}?`))?.url).toBe(`${LIST}?status=APPLIED&status=VIEWED`);

    await user.click(await screen.findByRole('button', { name: /Md. Rakib Hasan/ }));
    expect(await screen.findByRole('link', { name: '01712345678' })).toHaveAttribute('href', 'tel:01712345678');
    expect(screen.getByText('Heavy vehicle driving')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Message for the job seeker/), 'Interview on Sunday, 10 am');
    await user.click(screen.getByRole('button', { name: 'Shortlist' }));

    expect(await screen.findByRole('button', { name: 'Interviewed' })).toBeInTheDocument();
    const decision = calls.find((call) => call.method === 'POST');
    expect(decision?.body).toEqual({ status: 'SHORTLISTED', note: 'Interview on Sunday, 10 am' });
    expect(decision?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
  });

  it('hides the phone number of an applicant who withdrew, and offers no decisions', async () => {
    mockApi({
      ...TAXONOMY,
      ...EMPLOYER,
      [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: liveJob },
      [`GET ${LIST}/counts`]: { status: 200, body: counts({ WITHDRAWN: 1 }) },
      [`GET ${LIST}`]: { status: 200, body: { items: [{ ...applicant, status: 'WITHDRAWN' }], nextCursor: null } },
      [`GET /api/v1/employer/applications/${applicant.id}`]: {
        status: 200,
        body: { ...openedApplicant, status: 'WITHDRAWN', phone: null, allowedDecisions: [] },
      },
    });
    renderApp(`/employer/jobs/${liveJob.id}/applicants?tab=WITHDRAWN&open=${applicant.id}`);

    expect(await screen.findByText(/no longer shown/)).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /0171/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Shortlist' })).not.toBeInTheDocument();
  });

  it('is shown on the employer’s job page as a card with the counts', async () => {
    mockApi({
      ...TAXONOMY,
      ...EMPLOYER,
      [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: liveJob },
      [`GET ${LIST}/counts`]: { status: 200, body: counts({ APPLIED: 2, VIEWED: 1 }) },
    });
    renderApp(`/employer/jobs/${liveJob.id}`);

    expect(await screen.findByText('3 people applied.')).toBeInTheDocument();
    expect(screen.getByText('2 new.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'See the applicants' })).toHaveAttribute(
      'href',
      `/employer/jobs/${liveJob.id}/applicants`,
    );
  });
});
