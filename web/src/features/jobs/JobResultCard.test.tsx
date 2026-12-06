import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import i18n from '../../i18n';
import { mockApi, renderApp } from '../../test/utils';
import { JobResultCard } from './JobResultCard';
import { nightGuardJob, pickupJob, TAXONOMY } from './testData';
import type { JobSummary } from './types';

function renderCard(job: JobSummary, link = true) {
  mockApi(TAXONOMY);
  return renderApp('/', { routes: [{ path: '/', element: <JobResultCard job={job} link={link} /> }] });
}

describe('JobResultCard', () => {
  it('shows the title, the verified employer, the wage, the place and distance, type, shift and when it was posted', async () => {
    renderCard(pickupJob);

    expect(await screen.findByRole('link', { name: 'Pickup driver' })).toHaveAttribute('href', `/jobs/${pickupJob.id}`);
    expect(screen.getByText('Karim Transport')).toBeInTheDocument();
    expect(screen.getByText('Verified')).toBeInTheDocument();
    expect(screen.getByText('৳15,000–20,000 / month')).toBeInTheDocument();
    expect(screen.getByText(/Mirpur 10, Dhaka/)).toBeInTheDocument();
    expect(screen.getByText('3.2 km away')).toBeInTheDocument();
    expect(screen.getByText('Full-time')).toBeInTheDocument();
    expect(screen.getByText('Day · 8:00 AM – 6:00 PM')).toBeInTheDocument();
    expect(screen.getByText('Posted 3 days ago')).toBeInTheDocument();
  });

  it('shows the Bangla title, and the wage and distance in Bangla digits, in Bangla', async () => {
    await i18n.changeLanguage('bn');
    renderCard(pickupJob);

    expect(await screen.findByRole('link', { name: 'পিকআপ ড্রাইভার' })).toBeInTheDocument();
    expect(screen.getByText('৳১৫,০০০–২০,০০০ / মাস')).toBeInTheDocument();
    expect(screen.getByText('৩.২ কিমি দূরে')).toBeInTheDocument();
    expect(screen.getByText('ফুল-টাইম')).toBeInTheDocument();
    expect(screen.getByText('৩ দিন আগে প্রকাশিত')).toBeInTheDocument();
    expect(screen.getByText('যাচাইকৃত')).toBeInTheDocument();
  });

  it('shows a day wage, a night shift and a post from today; no badge for an unverified employer, no distance without a point', async () => {
    renderCard(nightGuardJob);

    expect(await screen.findByRole('link', { name: 'Night security guard' })).toBeInTheDocument();
    expect(screen.getByText('Rahim Store')).toBeInTheDocument();
    expect(screen.queryByText('Verified')).not.toBeInTheDocument();
    expect(screen.getByText('৳700 / day')).toBeInTheDocument();
    expect(screen.getByText('Uttara, Dhaka')).toBeInTheDocument();
    expect(screen.queryByText(/km away/)).not.toBeInTheDocument();
    expect(screen.getByText('Temporary / daily')).toBeInTheDocument();
    expect(screen.getByText('Night · 8:00 PM – 6:00 AM')).toBeInTheDocument();
    expect(screen.getByText('Posted today')).toBeInTheDocument();
  });

  it('says "Remote" for a remote post, and shows a post that cannot be opened without a link', async () => {
    renderCard({ ...pickupJob, remote: true, areaName: null, distanceKm: null }, false);

    expect(await screen.findByText('Pickup driver')).toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
    expect(screen.getByText('Remote / work from home')).toBeInTheDocument();
  });
});
