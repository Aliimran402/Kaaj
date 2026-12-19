/// <reference lib="dom" />
import { expect, signUp, test, windowFor } from './kaaj.ts';

test('schedule numbers stay out of pay and rejected shift and job types stay out of results', async ({ page }) => {
  await page.goto('/jobs');
  const button = (name: string) => page.getByRole('button', { name, exact: true });
  const send = async (text: string) => {
    await page.getByRole('textbox').fill(text);
    await button('Update results').click();
  };
  await button('Describe the job you want').click();
  await send('Driver in Mirpur, 5 days a week, at least 20000 taka monthly, night shift');
  await expect(page).toHaveURL(/shift=NIGHT/);
  await send('No night shifts, only day shifts. Full-time, not part-time.');
  await expect(page).toHaveURL(/shift=DAY/);
  expect(Object.fromEntries(new URL(page.url()).searchParams)).toMatchObject({
    occupation: 'driver', wageMin: '20000', guaranteed: 'true', area: 'Mirpur', type: 'FULL_TIME',
  });
  const previous = page.url();
  await send('দিনের শিফট চাই না');
  await expect(page.getByText('Which shift would you prefer?')).toBeVisible();
  await expect(button('Day')).toHaveCount(0);
  await expect(page).toHaveURL(previous);
  await button('Night').click();
  await expect(page).toHaveURL(/shift=NIGHT/);
  await send('আমি রাতের শিফট চাই না। শুধু দিনের শিফট চাই।');
  await expect(page).toHaveURL(previous);
});

test('a guest refines a Banglish search with a map pin and a shorter distance', async ({ page }, testInfo) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await page.goto('/jobs');
  const button = (name: string) => page.getByRole('button', { name, exact: true });
  async function send(text: string) {
    await page.getByRole('textbox').fill(text);
    await button('Update results').click();
  }
  await button('Describe the job you want').click();
  await send('Mirpur e diner shift e driver er kaj chai. Mashe kom pokkhe 20 hajar taka.');
  await expect(page).toHaveURL(/guaranteed=true/);
  await send('৫ কিলোমিটারের মধ্যে দেখাও।');
  await expect(page.getByText('Where in Mirpur should we measure 5 km from?')).toBeVisible();
  expect(new URL(page.url()).searchParams.has('lat')).toBe(false);
  await button('Choose a starting point').click();
  const dialog = page.getByRole('dialog');
  const map = dialog.getByRole('region', { name: 'Map', exact: true });
  await map.focus();
  await page.keyboard.press('Enter');
  await expect(dialog.getByRole('slider')).toBeEnabled();
  await dialog.getByRole('button', { name: 'Show results' }).click();
  await expect(page).toHaveURL(/radiusKm=5/);
  const before = new URL(page.url());
  expect(Object.fromEntries(before.searchParams)).toMatchObject({
    occupation: 'driver', wageMin: '20000', guaranteed: 'true', area: 'Mirpur', shift: 'DAY',
  });
  expect(before.searchParams.has('lat')).toBe(true);
  await send('3 km');
  before.searchParams.set('radiusKm', '3');
  await expect(page).toHaveURL(before.href);
  await page.getByRole('button', { name: 'বাংলা', exact: true }).first().click();
  await expect(page.getByText('কী বদলাতে চান?')).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  await page.screenshot({ path: testInfo.outputPath('search-bn.png'), fullPage: true });
});

test('a worker corrects a guided answer, types after mic denial and reviews without saving', async ({ browser }, testInfo) => {
  const account = await signUp('SEEKER');
  const context = await windowFor(browser, account);
  try {
    await context.addInitScript(() => {
      Object.defineProperty(window.speechSynthesis, 'speak', {
        value: (utterance: SpeechSynthesisUtterance) => {
          document.documentElement.dataset.spoken = utterance.lang + ' ' + utterance.text;
          throw new Error('No voice installed');
        },
      });
      Object.defineProperty(navigator.mediaDevices, 'getUserMedia', {
        value: () => Promise.reject(new DOMException('Denied', 'NotAllowedError')),
      });
    });
    const page = await context.newPage();
    await page.setViewportSize({ width: 360, height: 800 });
    await page.goto('/seeker/profile/voice');
    const button = (name: string) => page.getByRole('button', { name, exact: true });
    async function answer(text: string) {
      await page.getByRole('textbox', { name: 'Your answer' }).fill(text);
      await button('Use answer').click();
    }
    await button('Guide me step by step').click();
    await page.getByText("I'll speak Bangla", { exact: true }).click();
    await expect(page.getByText('আপনার পুরো নাম কী?')).toBeVisible();
    await button('Read aloud').click();
    await expect(page.locator('html')).toHaveAttribute('data-spoken', 'bn-BD আপনার পুরো নাম কী?');
    await expect(page.getByText(/Playback failed/)).toBeVisible();
    await answer('আমার নাম রহিম। আমি পাঁচ বছর ধরে গাড়ি চালাই।');
    await expect(page.getByText('আপনি কোন এলাকায় কাজ করতে চান?')).toBeVisible();
    await button('Start recording').click();
    await expect(page.getByText(/wasn't allowed to use the microphone/)).toBeVisible();
    await answer('মিরপুরে। মাসে ২০ থেকে ২৫ হাজার টাকা চাই।');
    await expect(page.getByRole('heading', { name: /দিনের শিফট/ })).toBeVisible();
    await page.screenshot({ path: testInfo.outputPath('question.png'), fullPage: true });
    await answer('দিনের শিফটে। আর অভিজ্ঞতা পাঁচ বছর নয়, ছয় বছর।');
    await expect(page.getByText('আপনি কোন এলাকায় থাকেন?')).toBeVisible();
    await button('Review answers').click();
    const pay = page.getByRole('checkbox', { name: /Expected wage/ });
    await expect(pay).not.toBeChecked();
    await expect(page.getByRole('checkbox', { name: /Home location/ })).toHaveCount(0);
    await pay.check();
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
    await page.setViewportSize({ width: 1280, height: 900 });
    await page.screenshot({ path: testInfo.outputPath('review.png'), fullPage: true });
    await button('Fill my profile form').click();
    await expect(page.getByLabel('Experience', { exact: true })).toHaveValue('6');
    await expect(page.getByLabel('From (Tk)')).toHaveValue('20000');
    await expect(page.getByLabel('To (Tk)')).toHaveValue('25000');
    await expect(page.getByLabel('Preferred area')).toHaveValue('মিরপুর');
    await expect(page.getByLabel('Home location *')).toHaveValue('');
    await page.goto('/seeker/profile/voice');
    await button('Guide me step by step').click();
    await expect(page.getByText('What is your full name?')).toBeVisible();
    await answer('My name is Jamil');
    await button('Discard answers').click();
    expect((await account.api.get('/api/v1/seeker/profile')).status()).toBe(404);
  } finally {
    await context.close();
    await account.api.dispose();
  }
});
