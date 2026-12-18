/// <reference lib="dom" />
import { expect, signUp, test, windowFor } from './kaaj.ts';

test('a seeker masks a screenshot locally, corrects its text and clarifies a fee', async ({ browser }, testInfo) => {
  const account = await signUp('SEEKER');
  const context = await windowFor(browser, account);
  try {
    const page = await context.newPage();
    const submitted: string[] = [];
    page.on('request', request => {
      if (request.method() === 'POST' && request.url().includes('offer-check')) submitted.push(request.postData() ?? '');
    });
    await page.goto('/seeker/offer-check');
    const button = (name: string) => page.getByRole('button', { name, exact: true });
    await button('Screenshot').click();
    // Make a fictional offer and a private line to cover. No personal screenshots in the fixtures.
    const png = await page.evaluate(() => {
      const canvas = document.createElement('canvas');
      canvas.width = 1100;
      canvas.height = 300;
      const ctx = canvas.getContext('2d')!;
      ctx.fillStyle = 'white';
      ctx.fillRect(0, 0, 1100, 300);
      ctx.font = '60px Arial';
      ctx.fillStyle = 'black';
      ctx.fillText('Uniform cost Tk 650', 50, 100);
      ctx.fillText('PRIVATE', 50, 240);
      return canvas.toDataURL().split(',')[1];
    });
    await page.locator('input[type=file]').setInputFiles({
      name: 'offer.png', mimeType: 'image/png', buffer: Buffer.from(png, 'base64'),
    });
    const preview = page.getByLabel('Screenshot preview');
    await expect(preview).toBeVisible();
    const bounds = (await preview.boundingBox())!;
    await page.mouse.move(bounds.x + 5, bounds.y + bounds.height * 0.55);
    await page.mouse.down();
    await page.mouse.move(bounds.x + bounds.width * 0.35, bounds.y + bounds.height * 0.95);
    await page.mouse.up();
    await expect(button('Undo cover')).toBeEnabled();
    await button('Read text').click();
    const text = page.getByRole('textbox', { name: 'Review the screenshot text' });
    await expect(text).toHaveValue(/Uniform/i, { timeout: 45000 });
    await expect(text).not.toHaveValue(/PRIVATE/i);
    await page.getByText('Compare amounts with your screenshot').click();
    const copy = page.getByRole('img', { name: 'Screenshot preview' });
    await expect(copy).toBeVisible();
    await expect(copy).toHaveAttribute('src', /^blob:/);
    const masked = await copy.evaluate(async (img: HTMLImageElement) => {
      await img.decode();
      const canvas = document.createElement('canvas');
      const ctx = canvas.getContext('2d')!;
      ctx.drawImage(img, 0, 0, 300, 100);
      return Array.from(ctx.getImageData(18, 70, 1, 1).data);
    });
    expect(masked).toEqual([23, 35, 55, 255]);
    expect(submitted).toHaveLength(0);
    const offer = 'মিরপুরে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।';
    await text.fill(offer);
    await button('Check offer').click();
    await expect(page.getByRole('heading', { name: 'More information needed' })).toBeVisible();
    expect(submitted.map(body => JSON.parse(body))).toEqual([{ text: offer, useAi: false, answer: null }]);
    await expect(page.getByRole('heading', { name: 'From your screenshot' })).toBeVisible();
    await expect(page.locator('mark').first()).toContainText('২,৫০০');
    await expect(page.getByText('Similar wording in a sample scam')).toBeVisible();
    await page.screenshot({ path: testInfo.outputPath('desktop.png'), fullPage: true });
    await page.setViewportSize({ width: 360, height: 800 });
    await button('Yes, I have to pay first').click();
    await expect(page.getByRole('heading', { name: 'High risk' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Your answer' })).toBeVisible();
    await page.screenshot({ path: testInfo.outputPath('phone.png'), fullPage: true });
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
    await button('Edit offer').click();
    await button('Check offer').click();
    await button('No, the employer covers it').click();
    await expect(page.getByRole('heading', { name: 'Check carefully' })).toBeVisible();
    await expect(page.locator('mark')).toHaveText('আজই');
    await button('Check another offer').click();
    await expect(page.getByRole('textbox', { name: 'Job offer' })).toHaveValue('');
  } finally {
    await context.close();
    await account.api.dispose();
  }
});

test('reads Bangla on the device and lets the worker check the amount', async ({ browser }, testInfo) => {
  const account = await signUp('SEEKER');
  const context = await windowFor(browser, account);
  try {
    const page = await context.newPage();
    await page.goto('/seeker/offer-check');
    await page.getByRole('button', { name: 'বাংলা', exact: true }).first().click();
    await page.setViewportSize({ width: 360, height: 800 });
    await page.getByRole('button', { name: 'স্ক্রিনশট', exact: true }).click();
    const png = await page.evaluate(async () => {
      const canvas = document.createElement('canvas');
      canvas.width = 1100;
      canvas.height = 200;
      const ctx = canvas.getContext('2d')!;
      ctx.font = '64px "Noto Sans Bengali"';
      await document.fonts.load(ctx.font, 'টাকা');
      ctx.fillStyle = 'white';
      ctx.fillRect(0, 0, 1100, 200);
      ctx.fillStyle = 'black';
      ctx.fillText('বেতন ১৫০০০ টাকা', 50, 120);
      return canvas.toDataURL().split(',')[1];
    });
    await page.locator('input[type=file]').setInputFiles({
      name: 'offer.png', mimeType: 'image/png', buffer: Buffer.from(png, 'base64'),
    });
    await page.getByRole('button', { name: 'লেখা পড়ুন' }).click();
    const text = page.getByRole('textbox', { name: 'স্ক্রিনশটের লেখা মিলিয়ে নিন' });
    await expect(text).toHaveValue(/টাকা/u, { timeout: 30000 });
    await text.fill('বেতন ১৫০০০ টাকা। কিটের জন্য ৭০০ টাকা। আজই নিশ্চিত করুন।');
    await expect(page.getByText('কিটের জন্য ৭০০ টাকা', { exact: true })).toBeVisible();
    await page.screenshot({ path: testInfo.outputPath('bn.png'), fullPage: true });
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  } finally {
    await context.close();
    await account.api.dispose();
  }
});
