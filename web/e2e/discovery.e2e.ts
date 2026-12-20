import { test, expect } from '@playwright/test';

// No language override here. Check the default on a narrow touch screen.
test.use({ viewport: { width: 360, height: 800 }, hasTouch: true });

test('a guest starts in Bangla, searches by area and filters by map without an account', async ({ page }) => {
  await page.goto('/');
  await expect(page.locator('html')).toHaveAttribute('lang', 'bn');
  await page.getByRole('searchbox').fill('মিরপুর');
  await page.getByRole('button', { name: 'খুঁজুন', exact: true }).tap();
  await expect(page.getByRole('searchbox')).toHaveValue('মিরপুর');
  await page.getByRole('button', { name: 'English' }).tap();
  await page.getByRole('button', { name: 'Search by map' }).tap();
  const dialog = page.getByRole('dialog');
  const map = dialog.getByRole('region', { name: 'Map', exact: true });
  await expect(map.getByRole('button', { name: 'Zoom in' })).toBeVisible();
  await map.tap({ position: { x: 145, y: 120 } });
  await expect(dialog.getByText(/Pinned at/)).toBeVisible();
  await dialog.getByRole('button', { name: 'Remove pin' }).tap();
  await expect(dialog.getByRole('slider')).toBeDisabled();
  await map.focus();
  await page.keyboard.press('Enter');
  await expect(dialog.getByRole('slider')).toBeEnabled();
  await dialog.getByRole('slider').press('Home');
  await dialog.getByRole('button', { name: 'Show results' }).tap();
  await expect(page).toHaveURL(/radiusKm=1/);
  expect(new URL(page.url()).searchParams.get('q')).toBe('মিরপুর');
  await expect(page.getByRole('dialog')).toHaveCount(0);
  expect(await page.locator('html').evaluate((root: { scrollWidth: number }) => root.scrollWidth)).toBeLessThanOrEqual(360);
});

test('the employer shortcut preselects the role and the choice of language persists', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'English' }).tap();
  await page.getByRole('main').getByRole('link', { name: 'Post a job', exact: true }).tap();
  await expect(page.getByRole('radio', { name: /Employer/ })).toBeChecked();
  await page.reload();
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
  await expect(page.getByRole('radio', { name: /Employer/ })).toBeChecked();
});
