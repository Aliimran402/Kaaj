import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { justApplied } from '../applications/testData';
import { publicJob, TAXONOMY } from '../employer-jobs/testData';
import { rakibWithHome } from './testData';

/** The same post after the employer closed it on 5 December. */
const closedJob = { ...publicJob, state: 'CLOSED' as const, closedAt: '2026-12-05T06:00:00Z' };

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

describe('PublicJobPage', () => {
  it('shows a live post to anyone: the wage up front, the verified employer and what the job needs', async () => {
    mockApi({ ...TAXONOMY, [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: publicJob } });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByRole('heading', { level: 1, name: 'Pickup driver' })).toBeInTheDocument();
    expect(screen.getAllByText('৳15,000–20,000 / month').length).toBeGreaterThan(0);
    expect(screen.getByText('Karim Transport')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Business profile and reviews' })).toHaveAttribute(
      'href', `/businesses/${publicJob.employer?.id}`,
    );
    expect(screen.getAllByText('Verified').length).toBeGreaterThan(0);
    expect(screen.getByText('2 people needed')).toBeInTheDocument();
    expect(await screen.findByText('Pickup / truck driver')).toBeInTheDocument();
    expect(screen.getByText('Day · 8:00 AM – 6:00 PM')).toBeInTheDocument();
    expect(screen.getByText('Drive a pickup 10 hours a day.')).toBeInTheDocument();
    expect(screen.getByText('Certificate · Pickup / truck driver')).toBeInTheDocument();
    expect(screen.getByText('Open until 31 Dec 2026')).toBeInTheDocument();
    expect(screen.getByTestId('map')).toBeInTheDocument();
  });

  it('lets a job seeker save the job, and says how far it is from their home area', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    let saved = [publicJob.id];
    const { calls } = mockApi({
      ...TAXONOMY,
      'GET /api/v1/me': { status: 200, body: seeker },
      'GET /api/v1/seeker/profile': { status: 200, body: rakibWithHome },
      'GET /api/v1/seeker/saved-jobs/ids': () => ({ status: 200, body: { jobIds: saved } }),
      [`DELETE /api/v1/seeker/saved-jobs/${publicJob.id}`]: () => {
        saved = [];
        return { status: 204 };
      },
      [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: publicJob },
    });
    const { user } = renderApp(`/jobs/${publicJob.id}`);

    // Mirpur 10 to the workplace in Tongi
    expect(await screen.findByText('10 km from your home area (Mirpur 10)')).toBeInTheDocument();
    const save = screen.getByRole('button', { name: 'Save "Pickup driver"' });
    await waitFor(() => expect(save).toHaveAttribute('aria-pressed', 'true'));
    expect(save).toHaveTextContent('Saved');

    await user.click(save);

    await waitFor(() => expect(save).toHaveAttribute('aria-pressed', 'false'));
    expect(save).toHaveTextContent('Save');
    expect(calls.find((call) => call.method === 'DELETE')?.url).toBe(`/api/v1/seeker/saved-jobs/${publicJob.id}`);
  });

  it('offers a guest to sign in to save the job', async () => {
    mockApi({ ...TAXONOMY, [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: publicJob } });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByRole('link', { name: 'Sign in to save this job' })).toHaveAttribute(
      'href',
      `/login?next=${encodeURIComponent(`/jobs/${publicJob.id}`)}`,
    );
  });

  it('shows no save button to an employer', async () => {
    mockApi({
      ...TAXONOMY,
      'GET /api/v1/me': { status: 200, body: employerUser },
      [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: publicJob },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByRole('heading', { level: 1, name: 'Pickup driver' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Save/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Sign in to save this job' })).not.toBeInTheDocument();
    expect(screen.queryByText(/from your home area/)).not.toBeInTheDocument();
  });

  it('shows the last day to apply that the employer chose', async () => {
    mockApi({
      ...TAXONOMY,
      [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: { ...publicJob, deadline: '2026-12-20' } },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByText('Open until 20 Dec 2026')).toBeInTheDocument();
  });

  it('keeps a closed post\'s page, says it is closed and offers nothing to apply, save or report', async () => {
    mockApi({ ...TAXONOMY, [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: closedJob } });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByRole('heading', { level: 1, name: 'Pickup driver' })).toBeInTheDocument();
    expect(screen.getByText('This job is closed and no longer takes applications.')).toBeInTheDocument();
    expect(screen.getByText('Closed on 5 Dec 2026')).toBeInTheDocument();
    expect(screen.queryByText(/^Open until/)).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Find other jobs' })).toHaveAttribute('href', '/jobs');
    expect(screen.getByText('Drive a pickup 10 hours a day.')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Sign in to apply' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Sign in to save this job' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Report this post' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Sign in to report this post' })).not.toBeInTheDocument();
  });

  it('shows a job seeker who applied to a closed post where the application stands, and lets them unsave it', async () => {
    mockApi({
      ...TAXONOMY,
      'GET /api/v1/me': { status: 200, body: seeker },
      'GET /api/v1/seeker/profile': { status: 200, body: rakibWithHome },
      'GET /api/v1/seeker/saved-jobs/ids': { status: 200, body: { jobIds: [publicJob.id] } },
      [`GET /api/v1/seeker/applications/job/${publicJob.id}`]: { status: 200, body: justApplied },
      [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: closedJob },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByText('You applied')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Follow it on "My applications"' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Apply/ })).not.toBeInTheDocument();
    const save = await screen.findByRole('button', { name: 'Save "Pickup driver"' });
    await waitFor(() => expect(save).toHaveAttribute('aria-pressed', 'true'));
  });

  it('offers a job seeker nothing to apply or save on a closed post they never applied to or saved', async () => {
    mockApi({
      ...TAXONOMY,
      'GET /api/v1/me': { status: 200, body: seeker },
      'GET /api/v1/seeker/profile': { status: 200, body: rakibWithHome },
      'GET /api/v1/seeker/saved-jobs/ids': { status: 200, body: { jobIds: [] } },
      [`GET /api/v1/seeker/applications/job/${publicJob.id}`]: { status: 404 },
      [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: closedJob },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByText('This job is closed and no longer takes applications.')).toBeInTheDocument();
    expect(await screen.findByText('10 km from your home area (Mirpur 10)')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Apply/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Save/ })).not.toBeInTheDocument();
  });

  it('says when the employer has paused the post, and still lets people report it', async () => {
    mockApi({
      ...TAXONOMY,
      [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: { ...publicJob, state: 'PAUSED' } },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByText(/The employer has paused this post for now/)).toBeInTheDocument();
    expect(screen.getByText('Open until 31 Dec 2026')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Sign in to apply' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Sign in to report this post' })).toBeInTheDocument();
  });

  it("says so when the post doesn't exist or is under review", async () => {
    mockApi({
      [`GET /api/v1/jobs/${publicJob.id}`]: {
        status: 404,
        body: { status: 404, code: 'job.not-found', detail: "This job post doesn't exist or isn't open any more." },
      },
    });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByText("This job post doesn't exist or isn't open any more.")).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to home' })).toHaveAttribute('href', '/');
  });
});
