import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { employerUser } from '../employer-profile/testData';
import { publicJob, TAXONOMY } from '../employer-jobs/testData';
import { rakibWithHome } from './testData';

vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

describe('PublicJobPage', () => {
  it('shows a live post to anyone: the wage up front, the verified employer and what the job needs', async () => {
    mockApi({ ...TAXONOMY, [`GET /api/v1/jobs/${publicJob.id}`]: { status: 200, body: publicJob } });
    renderApp(`/jobs/${publicJob.id}`);

    expect(await screen.findByRole('heading', { level: 1, name: 'Pickup driver' })).toBeInTheDocument();
    expect(screen.getAllByText('৳15,000–20,000 / month').length).toBeGreaterThan(0);
    expect(screen.getByText('Karim Transport')).toBeInTheDocument();
    expect(screen.getAllByText('Verified').length).toBeGreaterThan(0);
    expect(screen.getByText('2 people needed')).toBeInTheDocument();
    expect(await screen.findByText('Pickup / truck driver')).toBeInTheDocument();
    expect(screen.getByText('Day · 8:00 AM – 6:00 PM')).toBeInTheDocument();
    expect(screen.getByText('Drive a pickup 10 hours a day.')).toBeInTheDocument();
    expect(screen.getByText('Professional driving licence · Light vehicle')).toBeInTheDocument();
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

  it("says so when the post is closed or doesn't exist", async () => {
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
