import { CircleCheck, CircleMinus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useMatchText, type Reader } from './matchText';
import type { Gap, Reason } from './types';

// View pieces of the match engine, shared by "Jobs for you" (M3-1) and ranked applicants (M3-2).

/** "৮৭% মিল" / "87% match" with a bar. The bar only repeats the number, so screen readers read the text. */
export function ScoreBar({ score, className = '' }: { score: number; className?: string }) {
  const { t } = useTranslation();
  const text = useMatchText();
  const percent = text.percent(score);
  return (
    <p className={`flex items-center gap-2 ${className}`}>
      <span aria-hidden className="h-2 w-20 shrink-0 overflow-hidden rounded-full bg-brand-soft sm:w-24">
        <span className="block h-full rounded-full bg-brand" style={{ width: `${percent}%` }} />
      </span>
      <span className="text-sm font-semibold whitespace-nowrap text-ink">
        {t('matching.score', { percent: text.number(percent) })}
      </span>
    </p>
  );
}

/** The reasons as short lines with a tick, the biggest first; `limit` shows only the first few. */
export function ReasonList({
  reasons,
  reader,
  label,
  limit,
  className = '',
}: {
  reasons: readonly Reason[];
  reader: Reader;
  label: string;
  limit?: number;
  className?: string;
}) {
  const text = useMatchText();
  const shown = text.visible(reasons, reader).slice(0, limit);
  if (shown.length === 0) return null;
  return (
    <ul aria-label={label} className={`space-y-1 ${className}`}>
      {shown.map((reason, index) => (
        <li key={`${reason.code}-${index}`} className="flex items-start gap-1.5 text-sm text-ink">
          <CircleCheck aria-hidden className="mt-0.5 size-4 shrink-0 text-success" />
          <span>{text.reason(reason, reader)}</span>
        </li>
      ))}
    </ul>
  );
}

/** What the applicant lacks, as amber chips; with `limit`, the rest as "+2 more". */
export function GapChips({ gaps, label, limit }: { gaps: readonly Gap[]; label: string; limit?: number }) {
  const { t } = useTranslation();
  const text = useMatchText();
  if (gaps.length === 0) return null;
  const shown = gaps.slice(0, limit);
  const rest = gaps.length - shown.length;
  return (
    <ul aria-label={label} className="flex flex-wrap gap-1.5">
      {shown.map((gap, index) => (
        <li
          key={`${gap.code}-${index}`}
          className="inline-flex max-w-full items-center gap-1 rounded-full border border-warning/30 bg-warning-soft px-2.5 py-0.5 text-xs font-semibold text-warning"
        >
          <CircleMinus aria-hidden className="size-3.5 shrink-0" />
          <span className="break-words">{text.gap(gap)}</span>
        </li>
      ))}
      {rest > 0 && (
        <li className="inline-flex items-center rounded-full bg-page px-2.5 py-0.5 text-xs font-semibold text-muted">
          {t('matching.more', { number: text.number(rest) })}
        </li>
      )}
    </ul>
  );
}
