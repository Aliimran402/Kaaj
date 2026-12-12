import {
  Ban,
  CircleQuestionMark,
  Eraser,
  Lightbulb,
  TriangleExclamationPoint,
  type LucideIcon,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { isKnownCode, sortFindings, type Finding, type FindingKind } from '../lib/trust';

const STYLE: Record<FindingKind, { icon: LucideIcon; box: string }> = {
  BLOCK: { icon: Ban, box: 'border-danger/30 bg-danger-soft text-danger' },
  REVIEW: { icon: TriangleExclamationPoint, box: 'border-warning/30 bg-warning-soft text-warning' },
  QUESTION: { icon: CircleQuestionMark, box: 'border-brand/20 bg-brand-soft text-ink' },
  NUDGE: { icon: Lightbulb, box: 'border-brand/20 bg-brand-soft text-ink' },
  REMOVED: { icon: Eraser, box: 'border-line bg-page text-muted' },
};

/**
 * What the rule checks (and the AI check) found, in plain words, most serious first, each with the words of the post it
 * is about. Every warning or block says why (context file §10.1).
 */
export function FindingList({ findings, compact = false }: { findings: readonly Finding[]; compact?: boolean }) {
  const { t } = useTranslation();
  const items = sortFindings(findings);
  if (items.length === 0) return null;
  return (
    <ul className={compact ? 'space-y-1.5' : 'space-y-2'}>
      {items.map((finding) => {
        const { icon: Icon, box } = STYLE[finding.kind];
        return (
          <li
            key={`${finding.kind}-${finding.code}-${finding.quote ?? ''}`}
            className={`flex gap-2 rounded-xl border px-3 py-2 text-sm ${box}`}
          >
            <Icon aria-hidden className="mt-0.5 size-4 shrink-0" />
            <span className="min-w-0">
              <span className="font-semibold">{t(`findings.kind.${finding.kind}`)}: </span>
              {isKnownCode(finding.code) ? t(`findings.code.${finding.code}`) : t('findings.other')}
              {finding.quote && (
                <span className="ms-1 inline-block max-w-full rounded bg-white/70 px-1 text-xs font-medium break-words text-ink">
                  “{finding.quote}”
                </span>
              )}
            </span>
          </li>
        );
      })}
    </ul>
  );
}
