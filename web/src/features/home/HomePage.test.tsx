import { act, fireEvent, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { mockApi, renderApp, seeker } from '../../test/utils';
import { adminUser, employerUser } from '../employer-profile/testData';
import { nightGuardJob, pickupJob, results, TAXONOMY } from '../jobs/testData';
import { HomeBanner } from './HomeBanner';
import { HowItWorks } from './HowItWorks';

/** Each action names its destination and includes the guidance in its accessible name. */
async function stepLink(name: string, text: string | RegExp) {
  const step = (await screen.findByText(text)).closest('li');
  if (!step) throw new Error(`No step "${text}"`);
  const link = within(step).getByRole('link');
  expect(link).toHaveAccessibleName(new RegExp('^' + name + ' '));
  return link;
}

describe('HomePage', () => {
  it('keeps the guide paused across role changes until the visitor resumes it', async () => {
    const { user } = renderApp('/', { routes: [{ path: '/', element: <HowItWorks /> }] });
    await user.click(screen.getByRole('button', { name: 'Pause step animations' }));
    expect(screen.getByRole('tabpanel')).toHaveAttribute('data-motion', 'paused');
    await user.click(screen.getByRole('tab', { name: 'For employers' }));
    expect(screen.getByRole('tabpanel')).toHaveAttribute('data-motion', 'paused');
    await user.click(screen.getByRole('button', { name: 'Resume step animations' }));
    expect(screen.getByRole('tabpanel')).toHaveAttribute('data-motion', 'playing');
    expect(screen.getByRole('tab', { selected: true })).toHaveAccessibleName('For employers');
  });

  it('switches the three-step guide and registration link together by keyboard or click', async () => {
    mockApi();
    const { user } = renderApp('/#how-it-works');
    const guide = within(await screen.findByRole('region', { name: 'How Kaaj works' }));
    const seekers = guide.getByRole('tab', { name: 'For job seekers', selected: true });
    const employers = guide.getByRole('tab', { name: 'For employers' });
    expect(guide.getAllByRole('listitem')).toHaveLength(3);
    expect(guide.getByRole('link', { name: 'Sign up as a job seeker' })).toHaveAttribute('href', '/register?role=SEEKER');
    await user.click(seekers);
    await user.keyboard('{ArrowRight}');
    expect(employers).toHaveFocus();
    expect(guide.getByRole('tabpanel', { name: 'For employers' })).toHaveTextContent('Get verified');
    expect(guide.getAllByRole('listitem')).toHaveLength(3);
    expect(guide.getByRole('link', { name: 'Sign up as an employer' })).toHaveAttribute('href', '/register?role=EMPLOYER');
    await user.keyboard('{Home}');
    expect(seekers).toHaveFocus();
    await user.click(employers);
    expect(employers).toHaveAttribute('aria-selected', 'true');
    await user.keyboard('{ArrowLeft}');
    expect(guide.getByRole('tabpanel', { name: 'For job seekers' })).toHaveTextContent('Apply with one tap');
  });

  it('starts signed-in employers on their own steps without a registration prompt', async () => {
    const { user } = renderApp('/', { routes: [{ path: '/', element: <HowItWorks accountRole="EMPLOYER" /> }] });
    expect(screen.getByRole('tab', { selected: true })).toHaveAccessibleName('For employers');
    expect(screen.queryByRole('link')).toBeNull();
    await user.click(screen.getByRole('tab', { name: 'For job seekers' }));
    expect(screen.queryByRole('link')).toBeNull();
  });

  it('wraps the banner, supports the keyboard and keeps the search query across changes', async () => {
    const { user } = renderApp('/', { routes: [{ path: '/', element: <HomeBanner /> }] });
    const search = screen.getByRole('searchbox');
    await user.type(search, 'driver মিরপুর');
    await user.click(screen.getByRole('button', { name: 'Previous slide' }));
    expect(screen.getByRole('heading')).toHaveTextContent('Looking for workers?');
    await user.keyboard('{ArrowRight}');
    expect(screen.getByRole('heading')).toHaveTextContent('Tell us what you can do.');
    await user.click(screen.getByRole('button', { name: 'Show slide 2 of 3' }));
    expect(screen.getByRole('heading')).toHaveTextContent('Build your profile.');
    expect(screen.getByRole('searchbox')).toHaveValue('driver মিরপুর');
  });

  it('rotates the banner every five seconds, pauses during search and respects the pause button', () => {
    vi.useFakeTimers();
    try {
      renderApp('/', { routes: [{ path: '/', element: <HomeBanner /> }] });
      const advance = (ms = 5000) => act(() => { vi.advanceTimersByTime(ms); });
      const banner = screen.getByRole('region', { name: 'Kaaj highlights' });
      fireEvent.pointerEnter(banner, { pointerType: 'mouse' });
      advance(4999);
      expect(screen.getByRole('heading')).toHaveTextContent('Tell us what you can do.');
      advance(1);
      expect(screen.getByRole('heading')).toHaveTextContent('Build your profile.');
      const search = screen.getByRole('searchbox');
      fireEvent.focus(search);
      advance();
      expect(screen.getByRole('heading')).toHaveTextContent('Build your profile.');
      fireEvent.blur(search);
      advance();
      expect(screen.getByRole('heading')).toHaveTextContent('Looking for workers?');
      fireEvent.click(screen.getByRole('button', { name: 'Pause slides' }));
      advance();
      expect(screen.getByRole('heading')).toHaveTextContent('Looking for workers?');
      fireEvent.click(screen.getByRole('button', { name: 'Play slides' }));
      advance(4000);
      fireEvent.touchStart(banner, { touches: [{ clientX: 220, clientY: 180 }] });
      fireEvent.touchEnd(banner, { touches: [], changedTouches: [{ clientX: 100, clientY: 175 }] });
      advance(4999);
      expect(screen.getByRole('heading')).toHaveTextContent('Tell us what you can do.');
      advance(1);
      expect(screen.getByRole('heading')).toHaveTextContent('Build your profile.');
    } finally {
      vi.useRealTimers();
    }
  });

  it('keeps the banner still with reduced motion and allows manual navigation', async () => {
    vi.stubGlobal('matchMedia', () => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
    const { user } = renderApp('/', { routes: [{ path: '/', element: <HomeBanner /> }] });
    expect(screen.getByRole('button', { name: 'Play slides' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Next slide' }));
    expect(screen.getByRole('heading')).toHaveTextContent('Build your profile.');
  });

  it('includes the fourth vacancy in the slider even when just three fit on desktop', async () => {
    const jobs = Array.from({ length: 4 }, (_, i) => ({ ...pickupJob, id: String(i), titleEn: 'Driver ' + (i + 1) }));
    mockApi({ ...TAXONOMY, 'GET /api/v1/jobs': { status: 200, body: results(jobs) } });
    renderApp('/');
    const list = await screen.findByRole('list', { name: 'Latest jobs' });
    expect(within(list).getAllByRole('link', { name: /^Driver / })).toHaveLength(4);
    expect(within(list).getAllByRole('link', { name: pickupJob.employer.name })[0])
      .toHaveAttribute('href', `/businesses/${pickupJob.employer.id}`);
    expect(within(list).getByRole('link', { name: 'Driver 4' })).toHaveAttribute('href', '/jobs/3');
  });

  it('filters the latest jobs on the server and keeps the choice through the full results and Back', async () => {
    mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs': { status: 200, body: results([pickupJob]) },
      'GET /api/v1/jobs?type=TEMPORARY': { status: 200, body: results([nightGuardJob], { total: 6 }) },
    });
    const { user, router } = renderApp('/');
    expect(await screen.findByRole('link', { name: 'Pickup driver' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Temporary / daily' }));

    expect(await screen.findByRole('link', { name: 'Night security guard' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Pickup driver' })).not.toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('6 jobs found');
    await user.click(screen.getByRole('link', { name: 'View results' }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Find jobs' })).toBeInTheDocument();
    expect(router.state.location).toMatchObject({ pathname: '/jobs', search: '?type=TEMPORARY' });

    await router.navigate(-1);
    expect(await screen.findByRole('button', { name: 'Temporary / daily', pressed: true })).toBeInTheDocument();
  });

  it('can clear an empty preview without leaving home', async () => {
    mockApi({
      ...TAXONOMY,
      'GET /api/v1/jobs?type=PART_TIME': { status: 200, body: results([]) },
      'GET /api/v1/jobs': { status: 200, body: results([pickupJob]) },
    });
    const { user, router } = renderApp('/?type=PART_TIME');
    await user.click(await screen.findByRole('button', { name: 'See all jobs' }));
    expect(await screen.findByRole('link', { name: 'Pickup driver' })).toBeInTheDocument();
    expect(router.state.location).toMatchObject({ pathname: '/', search: '' });
    expect(screen.getByRole('button', { name: 'All', pressed: true })).toBeInTheDocument();
  });

  it("gives an admin a button for each queue: employers, job seekers' documents, reports and accounts", async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: adminUser } });
    renderApp('/');

    expect(await stepLink('Employer verification', "Review employer business profiles.")).toHaveAttribute(
      'href',
      '/admin/verification',
    );
    expect(await stepLink('Documents to review', "Review private training certificates.")).toHaveAttribute('href', '/admin/documents');
    expect(await stepLink('Moderation', 'Review reported job posts and chat messages.')).toHaveAttribute('href', '/admin/cases');
    expect(await stepLink('Users', /^Manage user accounts/)).toHaveAttribute('href', '/admin/users');
    expect(screen.queryByText('Coming soon')).not.toBeInTheDocument();
  });

  it('gives a job seeker a button for their profile, their documents and job search', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: seeker } });
    renderApp('/');

    expect(await stepLink('My profile', 'Build your profile: your skills, work area and expected pay.')).toHaveAttribute(
      'href',
      '/seeker/profile',
    );
    expect(await stepLink('Find jobs', 'Find jobs near you and apply with one tap.')).toHaveAttribute('href', '/jobs');
    expect(await stepLink('Check a job offer', 'Look for warning signs in a message or screenshot.')).toHaveAttribute(
      'href', '/seeker/offer-check',
    );
  });

  it('gives an employer a button for their business information and their job posts', async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: employerUser } });
    renderApp('/');

    expect(await stepLink('Business profile', 'Add your business details and get verified.')).toHaveAttribute('href', '/employer/profile');
    expect(await stepLink('Post a job', 'Post jobs with the wage, hours and place.')).toHaveAttribute('href', '/employer/jobs/new');
    // M3-2: the ranked applicants open from each post on "My jobs"
    expect(await stepLink('My jobs', 'See applicants ranked by fit.')).toHaveAttribute('href', '/employer/jobs');
  });
});
