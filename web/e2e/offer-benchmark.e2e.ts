/// <reference lib="dom" />
import { readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import type { Page } from '@playwright/test';
import { REPO } from './backend.ts';
import { expect, send, signUp, test, windowFor } from './kaaj.ts';

type Risk = 'HIGH' | 'MEDIUM' | 'LOW' | 'UNCLEAR';
type Assessment = {
  risk: Risk; evidence: { reason: string; quote: string }[]; example: string | null; aiUsed: boolean;
};
type Sample = { id: string; label: string; language: string; input: string; expectedExample: string; text: string };
type Outcome = Sample & {
  transcript: string; risk: Risk; retrieved: boolean; flagged: boolean; grounded: boolean; reasons: string[];
};

const normalize = (s: string) => s.normalize('NFC').replace(/\s+/gu, ' ').trim();

// Synthetic screenshots exercise real OCR without collecting or sending anyone's messages.
async function screenshot(page: Page, sample: Sample) {
  const jpeg = Number(sample.id.replace(/^V/, '')) % 4 < 2;
  const image = await page.evaluate(async ({ text, jpeg, bangla }) => {
    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d')!;
    const font = bangla ? '42px "Noto Sans Bengali"' : '42px Arial';
    if (bangla) await document.fonts.load(font, text);
    ctx.font = font;
    const lines: string[] = [];
    let line = '';
    for (const word of text.split(' ')) {
      const next = line ? line + ' ' + word : word;
      if (ctx.measureText(next).width > 1024) {
        lines.push(line);
        line = word;
      } else line = next;
    }
    lines.push(line);
    canvas.width = 1120;
    canvas.height = 75 * lines.length + 66;
    ctx.font = font;
    ctx.fillStyle = jpeg ? '#f1f5f9' : '#ffffff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = '#14223a';
    lines.forEach((s, i) => ctx.fillText(s, 46, 84 + i * 75));
    return canvas.toDataURL(jpeg ? 'image/jpeg' : 'image/png', 0.84).split(',')[1];
  }, { text: sample.text, jpeg, bangla: sample.language === 'bn' });
  return { name: jpeg ? 'offer.jpg' : 'offer.png', mimeType: jpeg ? 'image/jpeg' : 'image/png', buffer: Buffer.from(image, 'base64') };
}

async function evaluate(page: Page, sample: Sample): Promise<Outcome> {
  const button = (name: string) => page.getByRole('button', { name, exact: true });
  const field = page.locator('textarea');
  if (sample.input === 'image') {
    await button('Screenshot').click();
    await page.locator('input[type=file]').setInputFiles(await screenshot(page, sample));
    await button('Read text').click();
    await field.or(page.getByText(/Couldn’t read|Choose a smaller/)).first().waitFor({ timeout: 70000 });
    if (!await field.isVisible()) {
      await button('Paste text').click();
      return { ...sample, transcript: '', risk: 'UNCLEAR', retrieved: false, flagged: false, grounded: true, reasons: [] };
    }
  } else {
    await field.fill(sample.text);
  }
  // No transcript fixes or follow-up answers. This measures what a seeker sees on the first check.
  const transcript = await field.inputValue();
  const response = page.waitForResponse(r => r.url().endsWith('/api/v1/seeker/offer-check') && r.request().method() === 'POST');
  await button('Check offer').click();
  const reply = await response;
  expect(reply.ok()).toBe(true);
  const result: Assessment = await reply.json();
  expect(result.aiUsed).toBe(false);
  await button('Check another offer').waitFor();
  const flagged = result.risk === 'HIGH' || result.risk === 'MEDIUM';
  const marks = (await page.locator('mark').allTextContents()).map(normalize);
  const grounded = (!flagged || result.evidence.length > 0) && result.evidence.every(e =>
    e.quote.trim() && normalize(transcript).includes(normalize(e.quote)) && marks.some(m => m.includes(normalize(e.quote))));
  const retrieved = !!sample.expectedExample && normalize(result.example ?? '').includes(normalize(sample.expectedExample));
  await button('Check another offer').click();
  return { ...sample, transcript, risk: result.risk, retrieved, flagged, grounded, reasons: result.evidence.map(e => e.reason) };
}

test('score the 100 fictional offers through the actual checker', async ({ browser }) => {
  const mode = process.env.KAAJ_OFFER_BENCHMARK;
  test.skip(mode !== 'true' && mode !== 'validation', 'Opt in to the 50 local OCR runs');
  test.setTimeout(900000);
  const name = mode === 'validation' ? 'offer-validation' : 'offer-benchmark';
  const raw = await readFile(path.join(REPO, 'web/e2e', name + '.tsv'), 'utf8');
  const cases = raw.trim().split(/\r?\n/).slice(1).map(line => {
    const [id, label, language, input, expectedExample, text] = line.split('\t');
    return { id, label, language, input, expectedExample, text };
  });
  expect(cases).toHaveLength(100);
  expect(new Set(cases.map(s => s.id)).size).toBe(100);
  expect(new Set(cases.map(s => normalize(s.text))).size).toBe(100);
  if (mode === 'validation') {
    const original = await readFile(path.join(REPO, 'web/e2e/offer-benchmark.tsv'), 'utf8');
    const development = new Set(original.trim().split(/\r?\n/).slice(1).map(line => normalize(line.split('\t')[5])));
    expect(cases.filter(s => development.has(normalize(s.text)))).toEqual([]);
  }
  expect(cases.filter(s => s.expectedExample && s.label === 'scam')).toHaveLength(20);
  for (const label of ['scam', 'ordinary']) {
    for (const input of ['paste', 'image']) {
      expect(cases.filter(s => s.label === label && s.input === input)).toHaveLength(25);
    }
  }
  const outcomes: Outcome[] = [];
  // Four independent seekers stay under the normal per-account quota of 30 checks per hour.
  for (let i = 0; i < cases.length; i += 25) {
    const account = await signUp('SEEKER');
    const context = await windowFor(browser, account);
    try {
      const page = await context.newPage();
      await page.goto('/seeker/offer-check');
      for (const sample of cases.slice(i, i + 25)) outcomes.push(await evaluate(page, sample));
      await writeFile(path.join(REPO, 'target', name + '.json'), JSON.stringify(outcomes, null, 2));
    } finally {
      await context.close();
      await account.api.dispose();
    }
  }
  const detected = outcomes.filter(r => r.label === 'scam' && r.flagged).length;
  const falseAlarms = outcomes.filter(r => r.label === 'ordinary' && r.flagged).length;
  const inconclusive = outcomes.filter(r => r.risk === 'UNCLEAR').length;
  const closest = outcomes.filter(r => r.retrieved).length;
  const changed = outcomes.filter(r => normalize(r.text) !== normalize(r.transcript)).length;
  const ungrounded = outcomes.filter(r => !r.grounded).map(r => r.id);
  console.log({ detected, falseAlarms, inconclusive, closest, changed, ungrounded });
  expect.soft(detected).toBeGreaterThanOrEqual(45);
  expect.soft(falseAlarms).toBeLessThanOrEqual(5);
  expect.soft(closest).toBeGreaterThanOrEqual(16);
  expect.soft(ungrounded).toEqual([]);
});

// Recheck the exact OCR output against new server rules without changing the original evaluation scores.
test('replay both recorded sets through the offer API', async () => {
  test.skip(process.env.KAAJ_OFFER_BENCHMARK !== 'replay', 'Requires both browser evaluation reports');
  test.setTimeout(180000);
  for (const name of ['offer-benchmark', 'offer-validation']) {
    const previous: Outcome[] = JSON.parse(await readFile(path.join(REPO, 'target', name + '.json'), 'utf8'));
    expect(previous).toHaveLength(100);
    const results = [];
    for (let i = 0; i < previous.length; i += 25) {
      const account = await signUp('SEEKER');
      try {
        for (const { id, label, transcript, risk: original } of previous.slice(i, i + 25)) {
          if (!transcript) {
            results.push({ id, label, original, risk: 'UNCLEAR', flagged: false });
            continue;
          }
          const result = await send<Assessment>(account.api, 'POST', '/api/v1/seeker/offer-check', {
            data: { text: transcript, useAi: false, answer: null },
          });
          expect(result.aiUsed).toBe(false);
          const flagged = result.risk === 'HIGH' || result.risk === 'MEDIUM';
          if (flagged) expect(result.evidence.length).toBeGreaterThan(0);
          for (const e of result.evidence) expect(normalize(transcript)).toContain(normalize(e.quote));
          results.push({ id, label, original, risk: result.risk, flagged });
        }
      } finally {
        await account.api.dispose();
      }
    }
    await writeFile(path.join(REPO, 'target', name + '-replay.json'), JSON.stringify(results, null, 2));
    const detected = results.filter(r => r.label === 'scam' && r.flagged).length;
    const falseAlarms = results.filter(r => r.label === 'ordinary' && r.flagged).length;
    const changed = results.filter(r => r.original !== r.risk).map(r => r.id);
    console.log({ name, detected, falseAlarms, changed });
    expect.soft(detected).toBeGreaterThanOrEqual(45);
    expect.soft(falseAlarms).toBeLessThanOrEqual(5);
  }
});
