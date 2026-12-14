import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { addDays, dhakaToday } from '../employer-applicants/interview';
import { applicantMatch, rankedApplicant, rankedPage } from '../employer-applicants/testData';
import { liveJob, TAXONOMY } from '../employer-jobs/testData';
import { applicant, counts, employerUser, openedApplicant } from './testData';

const EMPLOYER = { 'GET /api/v1/me': { status: 200, body: employerUser } };
const LIST = `/api/v1/employer/jobs/${liveJob.id}/applications`;
const RANKED = `/api/v1/employer/jobs/${liveJob.id}/applicants`;
const ONE = `/api/v1/employer/applications/${applicant.id}`;

/** The post, its counts, the ranked list with Rakib, his opened application and his match. */
const POST_WITH_RAKIB = {
  ...TAXONOMY,
  ...EMPLOYER,
  [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: liveJob },
  [`GET ${LIST}/counts`]: { status: 200, body: counts({ APPLIED: 1, HIRED: 2 }) },
  [`GET ${RANKED}`]: { status: 200, body: rankedPage([rankedApplicant]) },
  [`GET ${ONE}`]: { status: 200, body: openedApplicant },
  [`GET ${ONE}/match`]: { status: 200, body: applicantMatch },
};

/** The texts of a list's items. */
function texts(list: HTMLElement) {
  return within(list)
    .getAllByRole('listitem')
    .map((item) => item.textContent);
}

describe('ApplicantsPage', () => {
  it('ranks the applicants with the score, two reasons and the gaps, and records a decision with a note', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = mockApi({
      ...POST_WITH_RAKIB,
      [`POST ${ONE}/status`]: (body) => ({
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
    expect(screen.getByRole('button', { name: 'Best match first' })).toHaveAttribute('aria-pressed', 'true');

    // In the list: the score, the top two reasons (never the employer's own "Verified employer") and two gaps
    const name = await screen.findByRole('button', { name: 'Md. Rakib Hasan' });
    expect(calls.find((call) => call.url.startsWith(`${RANKED}?`))?.url).toBe(
      `${RANKED}?sort=match&status=APPLIED&status=VIEWED`,
    );
    const row = within(name.closest('li') as HTMLElement);
    expect(row.getByText('86% match')).toBeInTheDocument();
    expect(texts(row.getByRole('list', { name: 'Why they fit' }))).toEqual([
      'Has the required certificate',
      "6 years' experience; 2 asked for",
    ]);
    expect(texts(row.getByRole('list', { name: 'What they lack' }))).toEqual([
      'Missing skill: Forklift driving',
      'Expects ৳22,000 a month; you offer ৳20,000',
      '+1 more',
    ]);

    // The opened application: the phone number and the whole match
    await user.click(name);
    expect(await screen.findByRole('link', { name: '01712345678' })).toHaveAttribute('href', 'tel:01712345678');
    const match = within(await screen.findByRole('region', { name: 'How well they fit' }));
    expect(match.getByText('Lives 4 km away')).toBeInTheDocument();
    expect(match.queryByText('Verified employer')).not.toBeInTheDocument();
    expect(texts(match.getByRole('list', { name: 'What they lack' }))).toHaveLength(3);
    expect(match.getByText("Night shift isn't their choice")).toBeInTheDocument();
    expect(match.getByText('Heavy vehicle driving')).toBeInTheDocument();
    expect(calls.some((call) => call.url === `${ONE}/match`)).toBe(true);

    await user.type(screen.getByLabelText(/Message for the job seeker/), 'Interview on Sunday, 10 am');
    await user.click(screen.getByRole('button', { name: 'Shortlist' }));

    expect(await screen.findByRole('button', { name: 'Call for interview' })).toBeInTheDocument();
    const decision = calls.find((call) => call.method === 'POST');
    expect(decision?.body).toEqual({ status: 'SHORTLISTED', note: 'Interview on Sunday, 10 am' });
    expect(decision?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
  });

  it('orders the list by when people applied', async () => {
    const { calls } = mockApi(POST_WITH_RAKIB);
    const { user } = renderApp(`/employer/jobs/${liveJob.id}/applicants`);

    await user.click(await screen.findByRole('button', { name: 'Applied first' }));
    await waitFor(() =>
      expect(calls.some((call) => call.url === `${RANKED}?sort=applied&status=APPLIED&status=VIEWED`)).toBe(true),
    );
    expect(screen.getByRole('button', { name: 'Applied first' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('calls an applicant for an interview with a day, a time and a place, checked before sending', async () => {
    const day = addDays(dhakaToday(), 2);
    const interview = { date: day, time: '10:30', place: 'Karim Transport, Tongi' };
    const { calls } = mockApi({
      ...POST_WITH_RAKIB,
      [`POST ${ONE}/status`]: {
        status: 200,
        body: {
          ...openedApplicant,
          status: 'INTERVIEWED',
          steps: [...openedApplicant.steps, { status: 'INTERVIEWED', at: '2026-12-07T04:00:00Z', note: null, interview }],
          allowedDecisions: ['HIRED', 'NOT_SELECTED'],
        },
      },
    });
    const { user } = renderApp(`/employer/jobs/${liveJob.id}/applicants?open=${applicant.id}`);

    await user.click(await screen.findByRole('button', { name: 'Call for interview' }));
    const form = within(screen.getByRole('form', { name: 'Interview details' }));
    fireEvent.change(form.getByLabelText('Day'), { target: { value: '2020-01-05' } });
    await user.click(form.getByRole('button', { name: 'Send the interview call' }));
    expect(form.getByText('Choose a day and time that is still ahead.')).toBeInTheDocument();
    expect(form.getByText('Write where the interview will be.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    fireEvent.change(form.getByLabelText('Day'), { target: { value: day } });
    fireEvent.change(form.getByLabelText('Time'), { target: { value: '10:30' } });
    await user.type(form.getByLabelText('Place'), '  Karim Transport, Tongi ');
    await user.click(form.getByRole('button', { name: 'Send the interview call' }));

    // The history shows the call as the job seeker sees it
    expect(await screen.findByText('Karim Transport, Tongi')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({ status: 'INTERVIEWED', note: null, interview });
    expect(screen.queryByRole('form', { name: 'Interview details' })).not.toBeInTheDocument();
  });

  it('shows the polite message the job seeker will get before declining', async () => {
    const { calls } = mockApi({
      ...POST_WITH_RAKIB,
      [`POST ${ONE}/status`]: { status: 200, body: { ...openedApplicant, status: 'NOT_SELECTED', allowedDecisions: [] } },
    });
    const { user } = renderApp(`/employer/jobs/${liveJob.id}/applicants?open=${applicant.id}`);

    await user.click(await screen.findByRole('button', { name: 'Decline' }));
    expect(screen.getByText('The job seeker will see this message:')).toBeInTheDocument();
    expect(screen.getByText(/The employer chose someone else this time/)).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Send and decline' }));
    await waitFor(() =>
      expect(calls.find((call) => call.method === 'POST')?.body).toEqual({ status: 'NOT_SELECTED', note: null }),
    );
  });

  it('hides the phone number of an applicant who withdrew, and offers no decisions', async () => {
    const { calls } = mockApi({
      ...TAXONOMY,
      ...EMPLOYER,
      [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: liveJob },
      [`GET ${LIST}/counts`]: { status: 200, body: counts({ WITHDRAWN: 1 }) },
      [`GET ${RANKED}`]: {
        status: 200,
        body: rankedPage([{ ...rankedApplicant, status: 'WITHDRAWN', applicant: null, badges: [], match: null }]),
      },
      [`GET ${ONE}`]: {
        status: 200,
        body: { ...openedApplicant, status: 'WITHDRAWN', phone: null, allowedDecisions: [] },
      },
    });
    renderApp(`/employer/jobs/${liveJob.id}/applicants?tab=WITHDRAWN&open=${applicant.id}`);

    expect(await screen.findByText(/no longer shown/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Md. Rakib Hasan' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /0171/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Shortlist' })).not.toBeInTheDocument();
    expect(calls.some((call) => call.url === `${ONE}/match`)).toBe(false);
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
