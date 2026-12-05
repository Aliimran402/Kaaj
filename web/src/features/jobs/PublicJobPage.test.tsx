import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp } from '../../test/utils';
import { publicJob, TAXONOMY } from '../employer-jobs/testData';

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
