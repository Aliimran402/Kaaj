import { fireEvent, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { createQueryClient } from '../lib/queryClient';
import { mockApi, renderApp, seeker } from '../test/utils';

describe('AppLayout', () => {
  it('lifts the homepage header on scroll and restores it at the top', async () => {
    mockApi();
    renderApp('/');
    const header = await screen.findByRole('banner');
    const height = vi.spyOn(header, 'offsetHeight', 'get').mockReturnValue(77);
    try {
      vi.stubGlobal('scrollY', 120);
      fireEvent.scroll(window);
      expect(header).toHaveAttribute('data-scrolled');
      vi.stubGlobal('scrollY', 0);
      fireEvent.scroll(window);
      expect(header).not.toHaveAttribute('data-scrolled');
    } finally {
      height.mockRestore();
      vi.unstubAllGlobals();
    }
  });

  it('enables smooth scrolling for section clicks only and clears it on leaving home', async () => {
    mockApi();
    const { user } = renderApp('/#latest-jobs');
    const nav = within(await screen.findByRole('navigation', { name: 'Main menu' }));
    expect(document.documentElement).not.toHaveClass('motion-safe:scroll-smooth');
    await user.click(nav.getByRole('link', { name: 'How it works' }));
    expect(document.documentElement).toHaveClass('motion-safe:scroll-smooth');
    await user.click(nav.getByRole('link', { name: 'Find jobs' }));
    await screen.findByRole('heading', { level: 1, name: 'Find jobs' });
    expect(document.documentElement).not.toHaveClass('motion-safe:scroll-smooth');
  });

  it('opens footer answers, switches languages and returns focus to the header', async () => {
    mockApi();
    const { user } = renderApp('/');
    const footer = within(await screen.findByRole('contentinfo'));
    const question = footer.getByText('Do I need a CV to apply?');
    const answer = footer.getByText(/No. Sign in as a job seeker/);
    expect(answer).not.toBeVisible();
    await user.click(question);
    expect(answer).toBeVisible();
    await user.selectOptions(footer.getByRole('combobox', { name: 'Language' }), 'bn');
    expect(footer.getByText('আবেদন করতে কি সিভি লাগবে?')).toBeVisible();
    expect(localStorage.getItem('kaaj.language')).toBe('bn');
    const scroll = vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
    await user.click(footer.getByRole('button', { name: 'উপরে ফিরুন' }));
    expect(screen.getByRole('banner')).toHaveFocus();
    expect(scroll).toHaveBeenCalledWith(expect.objectContaining({ top: 0 }));
    scroll.mockRestore();
  });

  it('preserves the job filter when jumping to reviews and offers both registration paths', async () => {
    mockApi({ 'GET /api/v1/reviews/latest': { status: 200, body: [] } });
    const { user } = renderApp('/?type=PART_TIME');
    const footer = within(await screen.findByRole('contentinfo'));
    expect(footer.getByRole('link', { name: 'Join as a job seeker' })).toHaveAttribute('href', '/register?role=SEEKER');
    expect(footer.getByRole('link', { name: 'Join as an employer' })).toHaveAttribute('href', '/register?role=EMPLOYER');
    const reviews = footer.getByRole('link', { name: 'Business reviews' });
    expect(reviews).toHaveAttribute('href', '/?type=PART_TIME#latest-reviews');
    await user.click(reviews);
    expect(await screen.findByRole('heading', { name: 'Business reviews' })).toHaveFocus();
  });

  it.each([
    ['SEEKER', '/seeker/applications'],
    ['EMPLOYER', '/employer/jobs/new'],
    ['ADMIN', '/admin/cases'],
  ])('shows footer shortcuts for %s accounts', async (role, path) => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: { ...seeker, role } } });
    renderApp('/jobs');
    const footer = within(await screen.findByRole('contentinfo'));
    const shortcuts = await footer.findByRole('navigation', { name: 'Your shortcuts' });
    expect(within(shortcuts).getAllByRole('link').map((link) => link.getAttribute('href'))).toContain(path);
    expect(footer.queryByRole('link', { name: 'Sign in to Kaaj' })).toBeNull();
    if (role === 'ADMIN') expect(footer.queryByRole('link', { name: 'Business reviews' })).toBeNull();
  });

  it('lets guests dismiss the mobile menu with Escape and returns focus to the trigger', async () => {
    mockApi();
    const { user } = renderApp('/');
    const trigger = await screen.findByRole('button', { name: 'Main menu' });
    const panel = document.getElementById(trigger.getAttribute('aria-controls')!)!;
    expect(panel).toHaveAttribute('hidden');
    await user.click(trigger);
    expect(trigger).toHaveAttribute('aria-expanded', 'true');
    expect(panel).not.toHaveAttribute('inert');
    expect(panel).toBeVisible();
    await user.tab();
    expect(document.activeElement).toHaveAttribute('href', '/jobs');
    await user.keyboard('{Escape}');
    expect(trigger).toHaveAttribute('aria-expanded', 'false');
    expect(trigger).toHaveFocus();
    expect(panel).toHaveAttribute('inert');
    expect(panel).toHaveAttribute('hidden');
    await user.tab();
    expect(panel.contains(document.activeElement)).toBe(false);
  });

  it('links the homepage sections in order while keeping the selected job type and moving focus', async () => {
    mockApi({ 'GET /api/v1/reviews/latest': { status: 200, body: [] } });
    const { user, router } = renderApp('/?type=PART_TIME');
    const nav = within(await screen.findByRole('navigation', { name: 'Main menu' }));
    expect(nav.getAllByRole('link').map((link) => link.getAttribute('href'))).toEqual([
      '/?type=PART_TIME#main',
      '/?type=PART_TIME#latest-jobs',
      '/?type=PART_TIME#latest-reviews',
      '/?type=PART_TIME#how-it-works',
      '/?type=PART_TIME#footer-help',
      '/jobs',
    ]);
    expect(await screen.findByRole('heading', { name: 'Latest jobs' })).toBeVisible();
    for (const link of nav.getAllByRole('link').slice(0, 5)) {
      await user.click(link);
      expect(router.state.location.search).toBe('?type=PART_TIME');
      expect(document.activeElement?.id).toBe(router.state.location.hash.slice(1));
    }
  });

  it('closes the guest menu on a section jump from another page', async () => {
    mockApi({ 'GET /api/v1/reviews/latest': { status: 200, body: [] } });
    const { user, router } = renderApp('/login');
    const trigger = await screen.findByRole('button', { name: 'Main menu' });
    await user.click(trigger);
    const menu = document.getElementById(trigger.getAttribute('aria-controls')!)!;
    await user.click(within(menu).getByRole('link', { name: 'Business reviews' }));
    expect(await screen.findByRole('heading', { name: 'Business reviews' })).toHaveFocus();
    expect(router.state.location).toMatchObject({ pathname: '/', hash: '#latest-reviews' });
    expect(trigger).toHaveAttribute('aria-expanded', 'false');
  });

  it('offers sign-in and sign-up to guests', async () => {
    mockApi();
    renderApp('/');

    expect(await screen.findByRole('heading', { level: 1 })).toHaveTextContent('Tell us what you can do.');
    const header = screen.getByRole('banner');
    expect(within(header).getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/login');
    expect(within(header).getByRole('link', { name: 'Create account' })).toHaveAttribute('href', '/register');
    expect(within(header).getByRole('link', { name: 'Find jobs' })).toHaveAttribute('href', '/jobs');
    expect(screen.getByRole('link', { name: 'Browse jobs without an account' })).toHaveAttribute('href', '/jobs');
  });

  it("lists a job seeker's pages, job search, saved jobs and applications first", async () => {
    mockApi({ 'GET /api/v1/me': { status: 200, body: seeker } });
    const { user } = renderApp('/');

    await user.click(await screen.findByRole('button', { name: 'Your account' }));

    const links = within(screen.getByRole('navigation', { name: 'Main menu' })).getAllByRole('link');
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/jobs',
      '/seeker/saved-jobs',
      '/seeker/applications',
      '/#latest-reviews',
      '/#how-it-works',
      '/#footer-help',
    ]);
    const header = within(screen.getByRole('banner'));
    expect(header.getByRole('link', { name: 'My profile' })).toHaveAttribute('href', '/seeker/profile');
    expect(header.getByRole('link', { name: 'Training certificates' })).toHaveAttribute('href', '/seeker/documents');
    expect(header.queryByRole('link', { name: 'Latest jobs' })).toBeNull();
    expect(screen.getAllByRole('link', { name: 'Saved jobs' }).length).toBeGreaterThan(1);
  });

  it('shows who is signed in, and signs out', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const { calls } = mockApi({
      'GET /api/v1/me': { status: 200, body: seeker },
      'POST /api/v1/auth/logout': { status: 204 },
    });
    const { user } = renderApp('/');

    await user.click(await screen.findByRole('button', { name: 'Your account' }));
    expect(screen.getAllByText('rahim@example.com').length).toBeGreaterThan(0);
    await user.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await within(screen.getByRole('banner')).findByRole('link', { name: 'Sign in' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Tell us what you can do.');
    const logout = calls.find((call) => call.url === '/api/v1/auth/logout');
    expect(logout?.headers.get('X-XSRF-TOKEN')).toBe('token-123');
  });

  it('switches the whole page to Bangla and remembers it', async () => {
    mockApi();
    const { user } = renderApp('/');

    await user.click(await screen.findByRole('button', { name: 'বাংলা' }));

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('আপনি কী কাজ পারেন বলুন');
    expect(document.documentElement.lang).toBe('bn');
    expect(localStorage.getItem('kaaj.language')).toBe('bn');
    expect(screen.getByRole('button', { name: 'বাংলা' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('warns when the server cannot be reached', async () => {
    mockApi({ 'GET /api/v1/me': { status: 503 } });
    const queryClient = createQueryClient();
    queryClient.setDefaultOptions({ queries: { retry: false } }); // skip the retries' waiting

    renderApp('/', { queryClient });

    expect(
      await screen.findByText("We can't reach the Kaaj server right now. Some things may not work."),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Tell us what you can do.');
  });
});
