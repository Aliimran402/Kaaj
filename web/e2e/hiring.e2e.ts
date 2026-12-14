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
