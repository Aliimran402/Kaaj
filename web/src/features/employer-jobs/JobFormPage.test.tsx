import { fireEvent, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { formatDay } from '../../lib/format';
import { mockApi, renderApp } from '../../test/utils';
import { employerUser, unverifiedProfile } from '../employer-profile/testData';
import { addDays, bangladeshDay } from './deadline';
import { draftJob, liveJob, TAXONOMY, verifiedProfile } from './testData';

// Leaflet needs a real browser layout; the map itself is not what these tests are about.
vi.mock('../../components/MapPicker', () => ({ MapPicker: () => <div data-testid="map" /> }));

const ME = { 'GET /api/v1/me': { status: 200, body: employerUser } };
const PROFILE = { 'GET /api/v1/employer/profile': { status: 200, body: verifiedProfile } };

describe('JobFormPage', () => {
  it('publishes a job in four steps, sending what the API expects with an idempotency key', async () => {
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...TAXONOMY,
      'POST /api/v1/employer/jobs?submit=true': { status: 201, body: liveJob },
      [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: liveJob },
    });
    const { user, router } = renderApp('/employer/jobs/new');

    expect(await screen.findByRole('heading', { level: 1, name: 'Post a job' })).toBeInTheDocument();
    // 1. The job
    await user.click(await screen.findByLabelText('Job title'));
    await user.paste('পিকআপ ড্রাইভার'); // pasting long Bangla texts keeps this long test quick
    await screen.findByRole('option', { name: 'Pickup / truck driver' }); // the category list has loaded
    await user.selectOptions(screen.getByLabelText('Job category'), 'pickup-driver');
    await user.clear(screen.getByLabelText('People needed'));
    await user.type(screen.getByLabelText('People needed'), '২');
    await user.click(screen.getByLabelText('Job description'));
    await user.paste('দিনে ১০ ঘণ্টা পিকআপ চালাতে হবে।');
    await user.click(screen.getByRole('button', { name: 'Next' }));
    // 2. Wage and hours
    expect(await screen.findByRole('heading', { name: 'Wage and hours' })).toBeInTheDocument();
    await user.type(screen.getByLabelText('Lowest wage (Tk)'), '১৫০০০');
    await user.type(screen.getByLabelText('Highest wage (Tk)'), '20000');
    await user.type(screen.getByLabelText('Work starts'), '08:00');
    await user.type(screen.getByLabelText('Work ends'), '18:00');
    await user.click(screen.getByRole('button', { name: 'Next' }));
    // 3. Workplace: the business's address and pin are already there
    expect(await screen.findByLabelText('Area')).toHaveValue('Station Road, Tongi');
    await user.click(screen.getByRole('button', { name: 'Next' }));
    // 4. Requirements, and the preview shows the card job seekers will see
    await user.click(await screen.findByRole('button', { name: 'Light vehicle driving' }));
    await user.selectOptions(screen.getByLabelText('Driving licence'), 'LIGHT');
    await user.click(screen.getByLabelText('Must be a professional licence'));
    expect(screen.getByText('৳15,000–20,000 / month')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Publish' }));

    expect(await screen.findByText('Your job is live. Job seekers can see it now.')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/employer/jobs/${liveJob.id}`);
    const post = calls.find((call) => call.method === 'POST');
    expect(post?.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
    expect(post?.body).toEqual({
      titleBn: 'পিকআপ ড্রাইভার',
      titleEn: null,
      descriptionBn: 'দিনে ১০ ঘণ্টা পিকআপ চালাতে হবে।',
      descriptionEn: null,
      occupation: 'pickup-driver',
      jobType: 'FULL_TIME',
      shift: 'DAY',
      hours: '08:00-18:00',
      openings: 2,
      wageMin: 15000,
      wageMax: 20000,
      wagePeriod: 'MONTHLY',
      latitude: 23.8916,
      longitude: 90.4023,
      areaName: 'Station Road, Tongi',
      remote: false,
      minExperienceYears: null,
      skills: ['Light vehicle driving'],
      requiredDocuments: ['DRIVING_PRO_LIGHT'],
      deadline: null,
    });
  }, 15_000); // four steps of typing: slow when every test file runs at once

  it('shows what a post still needs before it goes live, and saves it as a draft meanwhile', async () => {
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...TAXONOMY,
      'POST /api/v1/employer/jobs?submit=false': { status: 201, body: draftJob },
      [`GET /api/v1/employer/jobs/${draftJob.id}`]: { status: 200, body: draftJob },
    });
    const { user } = renderApp('/employer/jobs/new');

    await user.type(await screen.findByLabelText('Job title'), 'ওয়েল্ডার');
    await user.click(screen.getByRole('button', { name: 'Requirements' })); // the steps can be opened in any order
    await user.click(await screen.findByRole('button', { name: 'Publish' }));

    // Back on the first step that has a problem, and nothing was sent
    expect(await screen.findByText('Choose the job category.')).toBeInTheDocument();
    expect(screen.getByText('Describe the work: the duties and what you offer.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByText('Draft saved.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toMatchObject({ titleBn: 'ওয়েল্ডার', wageMin: null });
  });

  it('lets the employer choose the last day to apply, today or later', async () => {
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...TAXONOMY,
      'POST /api/v1/employer/jobs?submit=false': { status: 201, body: draftJob },
      [`GET /api/v1/employer/jobs/${draftJob.id}`]: { status: 200, body: draftJob },
    });
    const { user } = renderApp('/employer/jobs/new');
    const today = bangladeshDay(new Date());
    const lastDay = addDays(today, 10);

    await user.type(await screen.findByLabelText('Job title'), 'ওয়েল্ডার');
    const deadline = screen.getByLabelText(/Last day to apply/);
    expect(deadline).toHaveAttribute('min', today);
    expect(deadline).toHaveAttribute('max', addDays(today, 90));

    fireEvent.change(deadline, { target: { value: addDays(today, -1) } });
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByText('This day has passed. Choose today or a later day.')).toBeInTheDocument();
    fireEvent.change(deadline, { target: { value: addDays(today, 91) } });
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(
      await screen.findByText('A post can stay open for at most 90 days after it first went live. Choose an earlier day.'),
    ).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'POST')).toBe(false);

    fireEvent.change(deadline, { target: { value: lastDay } });
    const date = formatDay(lastDay, 'en');
    expect(await screen.findByText(`Apply by ${date}`)).toBeInTheDocument(); // on the preview card
    expect(
      screen.getByText(`Once published, job seekers can apply until ${date}. Then the post closes by itself.`),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByText('Draft saved.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'POST')?.body).toMatchObject({ titleBn: 'ওয়েল্ডার', deadline: lastDay });
  });

  it("tells an employer who isn't verified yet that the post goes live once they are", async () => {
    const waiting = { ...draftJob, statusReason: 'AWAITING_VERIFICATION' as const, awaitingVerification: true };
    mockApi({
      ...ME,
      ...TAXONOMY,
      'GET /api/v1/employer/profile': { status: 200, body: unverifiedProfile },
      'POST /api/v1/employer/jobs?submit=false': { status: 201, body: waiting },
      [`GET /api/v1/employer/jobs/${draftJob.id}`]: { status: 200, body: waiting },
    });
    const { user } = renderApp('/employer/jobs/new');

    expect(
      await screen.findByText(/Your business isn't verified yet. You can prepare and publish the post now/),
    ).toBeInTheDocument();
    await user.type(screen.getByLabelText('Job title'), 'ওয়েল্ডার');
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(
      await screen.findByText('Your post is ready. It goes live by itself as soon as your business is verified.'),
    ).toBeInTheDocument();
  });

  it('edits a live post: it stays live and must stay complete', async () => {
    const live = { ...liveJob, publishedAt: new Date().toISOString() }; // well within its 30 days
    const { calls } = mockApi({
      ...ME,
      ...PROFILE,
      ...TAXONOMY,
      [`GET /api/v1/employer/jobs/${liveJob.id}`]: { status: 200, body: live },
      [`PUT /api/v1/employer/jobs/${liveJob.id}?submit=false`]: (body) => ({
        status: 200,
        body: { ...live, ...(body as object) },
      }),
    });
    const { user } = renderApp(`/employer/jobs/${liveJob.id}/edit`);

    expect(await screen.findByLabelText('Job title')).toHaveValue('পিকআপ ড্রাইভার');
    expect(screen.queryByRole('button', { name: 'Publish' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Next' }));
    await user.clear(await screen.findByLabelText('Highest wage (Tk)'));
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByText('Give the wage: job seekers always see it before they apply.')).toBeInTheDocument();
    expect(calls.some((call) => call.method === 'PUT')).toBe(false);

    await user.type(screen.getByLabelText('Highest wage (Tk)'), '22000');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByText('Changes saved.')).toBeInTheDocument();
    expect(calls.find((call) => call.method === 'PUT')?.body).toMatchObject({ wageMax: 22000, wageMin: 15000 });
  });
});
