import { CircleHelp, Info, ShieldAlert, TriangleAlert } from 'lucide-react';
import type { Ref } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '../../components/ui';
import { highlightParts } from '../../lib/trust';
import type { Answer, Assessment } from './api';

const tones = {
  HIGH: { icon: ShieldAlert, color: 'bg-danger-soft text-danger' },
  MEDIUM: { icon: TriangleAlert, color: 'bg-warning-soft text-warning' },
  LOW: { icon: Info, color: 'bg-brand-soft text-brand' },
  UNCLEAR: { icon: CircleHelp, color: 'bg-brand-soft text-brand' },
};

type Props = {
  result: Assessment;
  text: string;
  scanned: boolean;
  busy: boolean;
  onAnswer: (answer: Answer) => void;
  summary: Ref<HTMLHeadingElement>;
};

export function Result({ result, text, scanned, busy, onAnswer, summary }: Props) {
  const { t } = useTranslation();
  const { risk, evidence, askPayment, answer, example, aiUsed } = result;
  const { icon: Icon, color } = tones[risk];
  const confirmed = text.trim().normalize('NFC').replace(/[\r\n\u0085\u2028\u2029]+/gu, '\n').replace(/[^\S\n]+/gu, ' ');
  const parts = highlightParts(confirmed, evidence.map((item) => item.quote));
  return (
    <>
      <div className={'flex items-start gap-3 rounded-control p-4 ' + color} aria-live="polite">
        <Icon aria-hidden className="mt-1 size-6 shrink-0" />
        <div>
          <h2 ref={summary} tabIndex={-1} className="section-title scroll-mt-6 outline-none">{t(`offer.risk.${risk}`)}</h2>
          <p className="mt-1 text-sm">{t(`offer.advice.${risk}`)}</p>
        </div>
      </div>
      {answer && (
        <section>
          <h3 className="font-bold">{t('offer.yourAnswer')}</h3>
          <p className="mt-1">{t(`offer.answers.${answer}`)}</p>
          <p className="mt-1 text-sm text-muted">{t(`offer.change.${answer}`)}</p>
        </section>
      )}
      {askPayment && (
        <fieldset disabled={busy} className="space-y-2">
          <legend className="mb-3 font-bold">{t('offer.question')}</legend>
          {(['I_PAY', 'COMPANY_PAYS', 'UNSURE'] as const).map((choice) => (
            <Button key={choice} variant="secondary" className="w-full justify-start text-left" onClick={() => onAnswer(choice)}>
              {t(`offer.answers.${choice}`)}
            </Button>
          ))}
          {busy && <p role="status">{t('offer.checking')}</p>}
        </fieldset>
      )}
      <section>
        <h3 className="font-bold">{scanned ? t('offer.fromScreenshot') : t('offer.fromText')}</h3>
        <p className="mt-2 max-h-72 overflow-auto whitespace-pre-wrap wrap-anywhere rounded-control bg-page p-4" dir="auto">
          {parts.map((part, index) => part.hit ? (
            <mark key={index} className="bg-amber-200 text-ink">{part.text}</mark>
          ) : part.text)}
        </p>
        <ul className="divide-y divide-line">
          {evidence.map(({ reason, quote }) => (
            <li key={reason} className="pt-3 pb-2 text-sm">
              <strong className="wrap-anywhere">“{quote}”</strong>
              <p className="mt-1 text-muted">
                {reason === 'COST' && answer === 'I_PAY' ? t('offer.confirmedCost') : t(`offer.reasons.${reason}`)}
              </p>
            </li>
          ))}
        </ul>
      </section>
      {example && (
        <section className="border-t border-line pt-4">
          <h3 className="font-bold">{t('offer.similar')}</h3>
          <blockquote className="mt-2 wrap-anywhere text-sm" dir="auto">“{example}”</blockquote>
          <p className="mt-2 text-sm text-muted">{t('offer.similarHint')}</p>
        </section>
      )}
      <p className="text-sm text-muted">{aiUsed ? t('offer.usedAi') : t('offer.rules')}</p>
    </>
  );
}
