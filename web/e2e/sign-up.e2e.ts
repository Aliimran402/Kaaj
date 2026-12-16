import { codeFor, expect, newEmail, PASSWORD, test } from './kaaj.ts';

// M1 sign-up and sign-in, through the screens: the account form, the emailed code, signing out and back in.

test('a job seeker signs up, confirms the email, signs out and signs in again', async ({ page }) => {
  const email = newEmail('seeker');

  await page.goto('/register');
  await page.getByText('Job seeker', { exact: true }).click();
  await page.getByLabel('Email', { exact: true }).fill(email);
  await page.getByLabel('Password', { exact: true }).fill(PASSWORD);
  await page.getByRole('button', { name: 'Create account' }).click();

  await expect(page).toHaveURL(/\/verify/);
  await expect(page.getByRole('heading', { name: 'Confirm your email' })).toBeVisible();
  // A complete code is sent as soon as it is typed (no need to press Confirm)
  await page.getByLabel('6-digit code', { exact: true }).fill(await codeFor(email));

  // Signed in: the home page greets the job seeker and asks for a profile before it can pick jobs
  await expect(page.getByRole('heading', { name: 'Welcome to Kaaj' })).toBeVisible();
  await expect(page.getByRole('complementary').getByText(email, { exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Jobs for you', exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: "Create your profile and we'll pick jobs for you" })).toBeVisible();

  await page.getByRole('button', { name: 'Your account' }).click();
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('link', { name: 'Sign in' }).first()).toBeVisible();

  await page.goto('/login');
  await page.getByLabel('Email', { exact: true }).fill(email);
  await page.getByLabel('Password', { exact: true }).fill(PASSWORD);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  await expect(page.getByRole('complementary').getByText(email, { exact: true })).toBeVisible();
});

test('a wrong password is refused', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('Email', { exact: true }).fill(newEmail('nobody'));
  await page.getByLabel('Password', { exact: true }).fill('not-the-password');
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  await expect(page.getByRole('alert')).toBeVisible();
  await expect(page).toHaveURL(/\/login/);
});
