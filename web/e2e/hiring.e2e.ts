import path from 'node:path';
import { REPO } from './backend.ts';
import { expect, read, send, signInAsAdmin, signUp, test, windowFor, type Account } from './kaaj.ts';

// Modules 2 and 3 together: a verified employer's post reaches the "Jobs for you" feed of a job seeker who fits it, the
// job seeker applies with one click, and the employer sees the applicants ranked by fit, with the reasons. The set-up
// (accounts, profiles, the admin's approval, the post) goes through the API; the screens these features are about are
// driven as people use them. No AI key is given: matching and screening work on the rules, the same on every run.

test.describe.configure({ mode: 'serial' });

const TITLE = 'Pickup driver for a building materials shop';
const STRONG = 'Rahim Uddin';
const WEAK = 'Jamal Hossain';

let employer: Account;
let strong: Account;
let jobId: string;

test.beforeAll(async () => {
  // An employer that an admin approved (M1-3), and its post, live after the rule checks (M3-6)
  employer = await signUp('EMPLOYER');
  await send(employer.api, 'PUT', '/api/v1/employer/profile', {
    data: {
      name: 'Karim Building Supplies', kind: 'SME', address: 'Station Road, Tongi, Gazipur',
      latitude: 23.8916, longitude: 90.4023, contactPerson: 'Md. Karim', contactPhone: '01712-345678',
      contactEmail: 'info@example.com',
    },
  });
  const business = await send<{ id: string }>(employer.api, 'POST', '/api/v1/employer/profile/submit');
  const admin = await signInAsAdmin();
  await send(admin.api, 'POST', `/api/v1/admin/employers/${business.id}/verification`, { data: { decision: 'APPROVE' } });

  const job = await send<{ id: string }>(employer.api, 'POST', '/api/v1/employer/jobs?submit=true', {
    data: {
      titleBn: 'পিকআপ ড্রাইভার', titleEn: TITLE,
      descriptionBn: 'দোকানের মালামাল পিকআপে করে পৌঁছে দিতে হবে।', descriptionEn: 'Deliver the shop\'s goods by pickup.',
      occupation: 'pickup-driver', jobType: 'FULL_TIME', shift: 'DAY', hours: '08:00-16:00', openings: 2,
      wageMin: 16000, wageMax: 20000, wagePeriod: 'MONTHLY', latitude: 23.8916, longitude: 90.4023,
      areaName: 'Tongi, Gazipur', remote: false, minExperienceYears: 2, skills: ['Light vehicle driving'],
      requiredDocuments: [],
    },
  });
  jobId = job.id;
  expect((await read<{ status: string }>(employer.api, `/api/v1/employer/jobs/${jobId}`)).status).toBe('PUBLISHED');

  // Two job seekers: one who fits (a pickup driver who lives nearby), one who doesn't (a cook in Sylhet) and who
  // applies first, so "best match first" and "applied first" give different orders
  strong = await signUp('SEEKER');
  await send(strong.api, 'PUT', '/api/v1/seeker/profile', {
    data: {
      fullName: STRONG, phone: '01712-345678', homeArea: 'Tongi', homeLatitude: 23.8915, homeLongitude: 90.4023,
      primaryOccupation: 'pickup-driver', skills: ['Light vehicle driving', 'Route knowledge – Dhaka'],
      experienceYears: 5, expectedWageMin: 18000, wagePeriod: 'MONTHLY', jobType: 'FULL_TIME', shifts: ['DAY'],
    },
  });
  const weak = await signUp('SEEKER');
  await send(weak.api, 'PUT', '/api/v1/seeker/profile', {
    data: {
      fullName: WEAK, phone: '01812-345678', homeArea: 'Sylhet', homeLatitude: 24.8949, homeLongitude: 91.8687,
      primaryOccupation: 'cook', skills: [], experienceYears: 1, expectedWageMin: 30000, wagePeriod: 'MONTHLY',
      jobType: 'FULL_TIME', shifts: ['NIGHT'],
    },
  });
  await send(weak.api, 'POST', '/api/v1/seeker/applications', { data: { jobId } });
});

test('a job seeker who fits finds the post in "Jobs for you" and applies with one click', async ({ browser }) => {
  const page = await (await windowFor(browser, strong)).newPage();
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Jobs for you', exact: true })).toBeVisible();

  await page.getByRole('link', { name: TITLE }).first().click();
  await expect(page).toHaveURL(new RegExp(`/jobs/${jobId}$`));
  await expect(page.getByRole('heading', { name: TITLE, level: 1 })).toBeVisible();

  await page.getByRole('button', { name: 'Apply with my Kaaj profile' }).click();
  await expect(page.getByText('You applied').first()).toBeVisible();

  await page.goto('/seeker/applications');
  await expect(page.getByText(TITLE).first()).toBeVisible();
});

test('the employer sees the applicants ranked by how well they fit, with the reasons', async ({ browser }) => {
  const page = await (await windowFor(browser, employer)).newPage();
  await page.goto(`/employer/jobs/${jobId}/applicants`);
  await expect(page.getByRole('heading', { name: 'Applicants', level: 1 })).toBeVisible();

  const names = page.getByRole('main').locator('li h2');
  await expect(names).toHaveText([STRONG, WEAK]);
  await page.getByRole('button', { name: 'Applied first' }).click();
  await expect(names).toHaveText([WEAK, STRONG]);
  await page.getByRole('button', { name: 'Best match first' }).click();
  await expect(names).toHaveText([STRONG, WEAK]);

  // The best match, opened: why they fit
  await page.getByRole('button', { name: STRONG }).click();
  const fit = page.getByRole('region', { name: 'How well they fit' });
  await expect(fit).toBeVisible();
  await expect(fit.getByRole('list', { name: 'Why they fit' }).getByRole('listitem').first()).toBeVisible();
  await expect(fit.getByText('Light vehicle driving')).toBeVisible();
});

test('a private course certificate can earn a badge through admin review', async ({ browser }) => {
  const seekerWindow = await windowFor(browser, strong);
  const admin = await signInAsAdmin();
  const adminWindow = await windowFor(browser, admin);
  try {
    const seeker = await seekerWindow.newPage();
    await seeker.goto('/seeker/documents');
    await expect(seeker.getByTestId('file-input')).toBeDisabled();
    await seeker.getByLabel('Document type').selectOption('PRIVATE_TRAINING_CERT');
    await seeker.getByTestId('file-input').setInputFiles(path.join(REPO, 'demo', 'rahim-training-certificate.pdf'));
    const reviewer = await adminWindow.newPage();
    await reviewer.goto('/admin/documents');
    await reviewer.getByRole('button', { name: /Rahim Uddin/ }).click();
    await reviewer.getByLabel('Trade', { exact: true }).selectOption('pickup-driver');
    await reviewer.getByRole('button', { name: 'Verify', exact: true }).click();
    await expect(reviewer.getByText('Verified. The job seeker now has the badge.')).toBeVisible();
    await seeker.goto('/seeker/profile');
    await expect(seeker.getByRole('list', { name: 'Verified skill' }).first()).toContainText('Pickup / truck driver');
  } finally {
    await seekerWindow.close();
    await adminWindow.close();
    await admin.api.dispose();
  }
});

test('a shortlisted worker can report a fee request and both sides see the moderator’s removal', async ({ browser }) => {
  const admin = await signInAsAdmin();
  const windows = await Promise.all([employer, strong, admin].map((user) => windowFor(browser, user)));
  try {
    const [business, worker, reviewer] = await Promise.all(windows.map((context) => context.newPage()));
    await worker.setViewportSize({ width: 360, height: 800 });
    await business.goto(`/employer/jobs/${jobId}/applicants`);
    const firstTab = business.getByRole('tab', { name: /^To review/ });
    const lastTab = business.getByRole('tab', { name: /^Withdrawn/ });
    await firstTab.press('End');
    await expect(lastTab).toBeFocused();
    await expect(lastTab).toHaveAttribute('aria-selected', 'true');
    await lastTab.press('Home');
    await expect(firstTab).toBeFocused();
    await business.getByRole('button', { name: STRONG }).click();
    await business.getByRole('button', { name: 'Shortlist', exact: true }).click();
    await business.getByRole('button', { name: 'Message', exact: true }).click();

    await worker.goto('/seeker/applications');
    await worker.getByRole('button', { name: 'Message the employer' }).click();
    await expect(worker.getByRole('textbox', { name: 'Write a message' })).toBeVisible();

    const composer = business.getByRole('textbox', { name: 'Write a message' });
    await composer.fill('Call me on 01712-999888');
    await composer.press('Enter');
    await expect(worker.getByText('A phone number or contact was hidden')).toBeVisible();
    await expect(worker.getByRole('main')).not.toContainText('01712-999888');

    const request = 'Pay a registration fee of Tk 500 before starting.';
    await composer.fill(request);
    await business.getByRole('button', { name: 'Send', exact: true }).click();
    const message = worker.getByRole('listitem').filter({ hasText: request });
    await message.getByRole('button', { name: /Report this message/ }).click();
    const form = worker.getByRole('region', { name: 'Report this message' });
    await form.getByRole('radio', { name: 'They asked me for money' }).check();
    await form.getByRole('button', { name: 'Send report' }).click();
    await expect(worker.getByText('Thank you. A Kaaj admin will check this message.')).toBeVisible();

    await reviewer.goto('/admin/cases');
    await reviewer.getByRole('button', { name: /Pay a registration fee/ }).click();
    await expect(reviewer.getByRole('heading', { name: 'Reported chat message' })).toBeVisible();
    await reviewer.getByLabel('Note', { exact: true }).fill('Asked the applicant to pay a fee.');
    await reviewer.getByRole('button', { name: 'Remove the message', exact: true }).click();
    await expect(reviewer.getByText('The message is removed.')).toBeVisible();
    for (const page of [worker, business]) {
      await expect(page.getByText('Kaaj removed this message after a report.')).toBeVisible();
      await expect(page.getByRole('main')).not.toContainText(request);
    }
  } finally {
    await Promise.all(windows.map((context) => context.close()));
    await admin.api.dispose();
  }
});
