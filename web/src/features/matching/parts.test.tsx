import { QueryClientProvider } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import i18n from '../../i18n';
import { createQueryClient } from '../../lib/queryClient';
import { mockApi } from '../../test/utils';
import { TAXONOMY } from '../employer-jobs/testData';
import type { Reader } from './matchText';
import { GapChips, ReasonList, ScoreBar } from './parts';
import { GAP_CODES, REASON_CODES, type Gap, type Reason } from './types';

/** One reason of each code, with the values the server sends. */
const REASONS: Reason[] = [
  { code: 'LICENCE_OK', values: {} },
  { code: 'CERTIFICATE_OK', values: {} },
  { code: 'SKILLS_MATCH', values: { matched: 2, asked: 3 } },
  { code: 'OCCUPATION_MATCH', values: {} },
  { code: 'SIMILAR_WORK', values: {} },
  { code: 'NEAR_HOME', values: { km: 4.5 } },
  { code: 'WAGE_OK', values: {} },
  { code: 'EXPERIENCE_OK', values: { years: 6, asked: 2 } },
  { code: 'SHIFT_OK', values: { shift: 'DAY' } },
  { code: 'VERIFIED_EMPLOYER', values: {} },
];

/** One gap of each code. */
const GAPS: Gap[] = [
  { code: 'MISSING_DOCUMENT', values: { document: 'DRIVING_PRO_LIGHT' } },
  { code: 'MISSING_SKILL', values: { skill: 'Forklift driving' } },
  { code: 'LESS_EXPERIENCE', values: { years: 1, asked: 3 } },
  { code: 'BEYOND_RADIUS', values: { km: 14, radius: 10 } },
  { code: 'NO_HOME_AREA', values: {} },
  { code: 'WAGE_ABOVE_OFFER', values: { expected: 22000, offered: 18000 } },
  { code: 'SHIFT_MISMATCH', values: { shift: 'NIGHT' } },
];

const EXPECTED = {
  en: {
    seeker: [
      'Has the required licence',
      'Has the required certificate',
      'Has 2 of the 3 skills asked for',
      'Work in your occupation',
      'Similar to your past work',
      '4.5 km from home',
      'Pay meets your expectation',
      "6 years' experience; 2 asked for",
      'Day shift, as you prefer',
      'Verified employer',
    ],
    // An employer isn't told that they are verified
    employer: [
      'Has the required licence',
      'Has the required certificate',
      'Has 2 of the 3 skills asked for',
      'Works in this occupation',
      'Has done similar work',
      'Lives 4.5 km away',
      'Your pay meets their expectation',
      "6 years' experience; 2 asked for",
      'Day shift suits them',
    ],
    gaps: [
      'Not verified: Professional driving licence · Light vehicle',
      'Missing skill: Forklift driving',
      "1 year's experience; 3 asked for",
      'Lives 14 km away; travels up to 10 km',
      'Home area not on the map',
      'Expects ৳22,000 a month; you offer ৳18,000',
      "Night shift isn't their choice",
    ],
  },
  bn: {
    seeker: [
      'প্রয়োজনীয় লাইসেন্স আছে',
      'প্রয়োজনীয় সার্টিফিকেট আছে',
      'চাওয়া ৩টি দক্ষতার ২টি আছে',
      'আপনার পেশার কাজ',
      'আপনার আগের কাজের মতো',
      'বাসা থেকে ৪.৫ কিমি',
      'বেতন আপনার প্রত্যাশা পূরণ করে',
      '৬ বছরের অভিজ্ঞতা; চাওয়া হয়েছে ২ বছর',
      'আপনার পছন্দের দিনের বেলা শিফট',
      'যাচাইকৃত নিয়োগকর্তা',
    ],
    employer: [
      'প্রয়োজনীয় লাইসেন্স আছে',
      'প্রয়োজনীয় সার্টিফিকেট আছে',
      'চাওয়া ৩টি দক্ষতার ২টি আছে',
      'এই পেশাতেই কাজ করেন',
      'আগে একই রকম কাজ করেছেন',
      '৪.৫ কিমি দূরে থাকেন',
      'আপনার বেতন তাঁর প্রত্যাশা পূরণ করে',
      '৬ বছরের অভিজ্ঞতা; চাওয়া হয়েছে ২ বছর',
      'দিনের বেলা শিফট তাঁর পছন্দের',
    ],
    gaps: [
      'যাচাই হয়নি: পেশাদার ড্রাইভিং লাইসেন্স · হালকা যান',
      'দক্ষতা নেই: Forklift driving',
      '১ বছরের অভিজ্ঞতা; চাওয়া হয়েছে ৩ বছর',
      '১৪ কিমি দূরে থাকেন; ১০ কিমি পর্যন্ত যেতে চান',
      'বাসার এলাকা ম্যাপে দেওয়া নেই',
      'চান মাসে ৳২২,০০০; আপনি দিচ্ছেন ৳১৮,০০০',
      'রাতের বেলা শিফট তাঁর পছন্দের নয়',
    ],
  },
} as const;

function renderWithApi(ui: React.ReactElement) {
  mockApi(TAXONOMY);
  return render(<QueryClientProvider client={createQueryClient()}>{ui}</QueryClientProvider>);
}

function texts(name: string) {
  return within(screen.getByRole('list', { name }))
    .getAllByRole('listitem')
    .map((item) => item.textContent);
}

describe('match reasons and gaps', () => {
  it('cover every code the server sends', () => {
    expect(REASONS.map((reason) => reason.code)).toEqual([...REASON_CODES]);
    expect(GAPS.map((gap) => gap.code)).toEqual([...GAP_CODES]);
  });

  for (const language of ['en', 'bn'] as const) {
    for (const reader of ['seeker', 'employer'] as const satisfies readonly Reader[]) {
      it(`render every reason for the ${reader} in ${language === 'en' ? 'English' : 'Bangla'}`, async () => {
        await i18n.changeLanguage(language);
        renderWithApi(<ReasonList reasons={REASONS} reader={reader} label="Reasons" />);
        expect(texts('Reasons')).toEqual(EXPECTED[language][reader]);
      });
    }

    it(`render every gap as a chip in ${language === 'en' ? 'English' : 'Bangla'}`, async () => {
      await i18n.changeLanguage(language);
      renderWithApi(<GapChips gaps={GAPS} label="Gaps" />);
      // The licence's name comes from the badge texts (M1-1)
      expect(texts('Gaps')).toEqual(EXPECTED[language].gaps);
    });
  }

  it('say "has the skill" when the post asks for one skill', () => {
    renderWithApi(
      <ReasonList reasons={[{ code: 'SKILLS_MATCH', values: { matched: 1, asked: 1 } }]} reader="seeker" label="Reasons" />,
    );
    expect(texts('Reasons')).toEqual(['Has the skill asked for']);
  });

  it('show only the first reasons, and the rest of the gaps as a count', () => {
    renderWithApi(
      <>
        <ReasonList reasons={REASONS} reader="seeker" limit={3} label="Reasons" />
        <GapChips gaps={GAPS} limit={2} label="Gaps" />
      </>,
    );
    expect(texts('Reasons')).toHaveLength(3);
    expect(texts('Gaps')).toEqual(['Not verified: Professional driving licence · Light vehicle', 'Missing skill: Forklift driving', '+5 more']);
  });

  it('show the score as a percentage, in Bangla digits in Bangla', async () => {
    renderWithApi(<ScoreBar score={0.874} />);
    expect(screen.getByText('87% match')).toBeInTheDocument();
    await i18n.changeLanguage('bn');
    expect(await screen.findByText('৮৭% মিল')).toBeInTheDocument();
  });
});
