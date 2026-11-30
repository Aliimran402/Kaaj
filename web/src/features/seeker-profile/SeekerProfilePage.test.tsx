import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import i18n from '../../i18n';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { rahimBadge } from '../documents/testData';
import { employerUser } from '../employer-profile/testData';
import { rakib, taxonomyApi } from './testData';

const ME = { 'GET /api/v1/me': { status: 200, body: seeker } };

describe('SeekerProfilePage', () => {
  it('invites a new job seeker to create their profile', async () => {
    mockApi({ ...ME, ...taxonomyApi, 'GET /api/v1/seeker/profile': { status: 404, body: { code: 'seeker.profile.missing' } } });
    renderApp('/seeker/profile');

    expect(await screen.findByRole('heading', { name: "You don't have a profile yet" })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Create my profile' })).toHaveAttribute('href', '/seeker/profile/edit');
  });

  it('shows the "Verified Skill/Licence" badges from skill certification (M1-1)', async () => {
    mockApi({
      ...ME,
      ...taxonomyApi,
      'GET /api/v1/seeker/profile': { status: 200, body: rakib },
      'GET /api/v1/seeker/documents/badges': { status: 200, body: [rahimBadge] },
    });
    renderApp('/seeker/profile');

    expect(await screen.findByRole('heading', { level: 2, name: 'Verified licences & certificates' })).toBeInTheDocument();
    // Under the name, and in the card with the last valid day
    await waitFor(() => expect(screen.getAllByText('Professional driving licence · Light vehicle')).toHaveLength(2));
    expect(screen.getByText('· Valid until 30 Nov 2028')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Add or manage' })).toHaveAttribute('href', '/seeker/documents');
  });

  it('shows the saved profile and what would make it stronger', async () => {
    mockApi({ ...ME, ...taxonomyApi, 'GET /api/v1/seeker/profile': { status: 200, body: rakib } });
    renderApp('/seeker/profile');

    expect(await screen.findByRole('heading', { level: 2, name: 'Md. Rakib Hasan' })).toBeInTheDocument();
    expect(await screen.findByText("Driver · 6 years' experience")).toBeInTheDocument();
    expect(screen.getByText('Open to work')).toBeInTheDocument();
    expect(screen.getByText('Driver · Primary')).toBeInTheDocument();
    expect(screen.getByText('Pickup / truck driver')).toBeInTheDocument();
    expect(screen.getByText('2 occupations')).toBeInTheDocument();
    expect(screen.getByText('Route knowledge – Dhaka')).toBeInTheDocument();
    expect(screen.getByText('Current role')).toBeInTheDocument();
    expect(screen.getByText('6 years total')).toBeInTheDocument();
    expect(screen.getByText('৳22,000–28,000 / month')).toBeInTheDocument();
    expect(screen.getByText('Bangla, Basic English')).toBeInTheDocument();

    expect(screen.getByRole('meter', { name: 'Profile strength' })).toHaveAttribute('aria-valuenow', '72');
    const missing = within(screen.getByRole('list', { name: 'Still missing' }));
    expect(missing.getByRole('link', { name: /Education\s*\+10%/ })).toHaveAttribute('href', '/seeker/profile/edit#education');
    expect(missing.getByRole('link', { name: /Available shifts\s*\+8%/ })).toHaveAttribute('href', '/seeker/profile/edit#shifts');
    expect(screen.getByRole('link', { name: 'Add available shifts' })).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'Edit profile' })[0]).toHaveAttribute('href', '/seeker/profile/edit');
  });

  it('speaks Bangla with Bangla digits', async () => {
    await i18n.changeLanguage('bn');
    mockApi({ ...ME, ...taxonomyApi, 'GET /api/v1/seeker/profile': { status: 200, body: rakib } });
    renderApp('/seeker/profile');

    expect(await screen.findByText('ড্রাইভার · ৬ বছরের অভিজ্ঞতা')).toBeInTheDocument();
    expect(screen.getByText('৭২%')).toBeInTheDocument();
    expect(screen.getByText('০১৭১২৩৪৫৬৭৮')).toBeInTheDocument();
    expect(screen.getByText('৳২২,০০০–২৮,০০০ / মাস')).toBeInTheDocument();
  });

  it('is only for job seekers', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: employerUser } });
    renderApp('/seeker/profile');

    expect(await screen.findByRole('heading', { name: "This page isn't for your account" })).toBeInTheDocument();
  });
});
