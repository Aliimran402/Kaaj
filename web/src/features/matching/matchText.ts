import { useTranslation } from 'react-i18next';
import { formatNumber } from '../../lib/format';
import { useCodeLabel } from '../documents/codes';
import { SHIFTS } from '../seeker-profile/types';
import type { Gap, MatchValues, Reason, ReasonCode } from './types';

// Texts of the match engine's reason and gap codes, in the current language, with Bangla digits in Bangla.

/** Who reads a reason: the job seeker about a job (the feed), or the employer about an applicant (M3-2). */
export type Reader = 'seeker' | 'employer';

/** Reasons that tell this reader nothing: an employer knows whether they are verified. */
const HIDDEN: Record<Reader, readonly ReasonCode[]> = { seeker: [], employer: ['VERIFIED_EMPLOYER'] };

/** The codes whose text has a singular and a plural form, and the value that decides it. */
const COUNTED_BY: Partial<Record<Reason['code'] | Gap['code'], string>> = {
  SKILLS_MATCH: 'asked',
  EXPERIENCE_OK: 'years',
  LESS_EXPERIENCE: 'years',
};

export function useMatchText() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const codeLabel = useCodeLabel();
  const number = (value: string | number, options?: Intl.NumberFormatOptions) =>
    formatNumber(Number(value), language, options);

  /** Every value ready to read: numbers in the language's digits, a shift's name, a document's name. */
  function options(code: Reason['code'] | Gap['code'], values: MatchValues) {
    const text: Record<string, string | number> = {};
    for (const [key, value] of Object.entries(values)) {
      if (key === 'km' || key === 'radius') text[key] = number(value, { maximumFractionDigits: 1 });
      else if (key === 'shift') {
        const shift = SHIFTS.find((name) => name === value);
        text[key] = shift ? t(`seekerProfile.shiftNames.${shift}`) : String(value);
      } else if (key === 'document') text[key] = codeLabel([String(value)], null) || String(value);
      else if (typeof value === 'number') text[key] = number(value);
      else text[key] = value;
    }
    const countedBy = COUNTED_BY[code];
    if (countedBy && values[countedBy] != null) text.count = Number(values[countedBy]);
    return text;
  }

  return {
    /** The reasons this reader is shown, in the server's order (the biggest first). */
    visible: (reasons: readonly Reason[], reader: Reader) => reasons.filter((reason) => !HIDDEN[reader].includes(reason.code)),
    /** "৪ কিমি দূরে থাকেন" / "Lives 4 km away" */
    reason: (reason: Reason, reader: Reader): string => {
      const values = options(reason.code, reason.values);
      if (reader === 'seeker') return t(`matching.reasons.seeker.${reason.code}`, values);
      if (reason.code === 'VERIFIED_EMPLOYER') return t('matching.reasons.seeker.VERIFIED_EMPLOYER', values);
      return t(`matching.reasons.employer.${reason.code}`, values);
    },
    /** "দক্ষতা নেই: ফর্কলিফট চালানো" / "Missing skill: Forklift driving" */
    gap: (gap: Gap): string => t(`matching.gaps.${gap.code}`, options(gap.code, gap.values)),
    /** 0.874 → 87 */
    percent: (score: number) => Math.round(Math.min(1, Math.max(0, score)) * 100),
    number,
  };
}
