import { Bot, ListChecks, RotateCcw, Sparkles } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { Alert, Badge, Button, Card } from '../../components/ui';
import type { SeekerProfile } from '../seeker-profile/types';
import { VOICE_FIELDS, type VoiceChoice, type VoiceField, type VoiceResult } from './types';
import { useVoiceValueText } from './voiceText';

/**
 * View: what the voice note said, field by field, next to what the profile has now. The job seeker ticks what to keep;
 * "Fill my profile form" puts it into the form, where they check it and save (nothing is saved here).
 */
export function VoiceReview({
  result,
  profile,
  onRetry,
  guided = false,
}: {
  result: VoiceResult;
  profile: SeekerProfile | null;
  onRetry: () => void;
  guided?: boolean;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const navigate = useNavigate();
  const valueText = useVoiceValueText();
  const heard = VOICE_FIELDS.filter((field) => result.heard.includes(field));
  const [selected, setSelected] = useState<VoiceField[]>(() => guided
    ? heard.filter((field) => field !== 'phone' && field !== 'expectedWage' && !valueText(field, profile))
    : heard);
  const listFormat = new Intl.ListFormat(language === 'en' ? 'en' : 'bn', { type: 'conjunction' });

  function toggle(field: VoiceField) {
    setSelected((current) => (current.includes(field) ? current.filter((f) => f !== field) : [...current, field]));
  }

  function fill() {
    const choice: VoiceChoice = { fields: result.fields, selected };
    void navigate('/seeker/profile/edit', { state: { voice: choice } });
  }

  return (
    <div className="space-y-6">
      <Card className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="flex items-center gap-2 text-lg font-bold text-ink">
            <ListChecks aria-hidden className="size-5 text-brand" />
            {t('voiceProfile.review.title')}
          </h2>
          <Badge tone={result.source === 'AI' ? 'success' : 'brand'}>
            {result.source === 'AI' ? <Sparkles aria-hidden className="size-3.5" /> : <Bot aria-hidden className="size-3.5" />}
            {t(`voiceProfile.review.source.${result.source}`)}
          </Badge>
        </div>

        {heard.length === 0 ? (
          <Alert tone="warning">
            <p>{t('voiceProfile.review.nothing')}</p>
          </Alert>
        ) : (
          <>
            <p className="text-sm text-muted">{t(guided ? 'guide.confirm' : 'voiceProfile.review.choose')}</p>
            <ul className="divide-y divide-line border-y border-line">
              {heard.map((field) => {
                const now = valueText(field, profile);
                const suggested = valueText(field, result.fields);
                return (
                  <li key={field}>
                    <label className="flex min-h-11 cursor-pointer items-start gap-3 p-3 hover:bg-page">
                      <input
                        type="checkbox"
                        className="mt-1 size-5 shrink-0 accent-brand"
                        checked={selected.includes(field)}
                        onChange={() => toggle(field)}
                      />
                      <span className="min-w-0 flex-1">
                        <span className="block text-sm font-semibold text-muted">{t(`voiceProfile.fieldNames.${field}`)}</span>
                        <span className="block font-semibold break-words text-ink">{suggested}</span>
                        {profile && (
                          <span className="block text-xs text-muted">
                            {t('voiceProfile.review.now', { value: now || t('common.notSet') })}
                          </span>
                        )}
                      </span>
                    </label>
                  </li>
                );
              })}
            </ul>
          </>
        )}

        {result.notHeard.length > 0 && heard.length > 0 && (
          <p className="text-sm text-muted">
            {t('voiceProfile.review.notHeard', {
              fields: listFormat.format(result.notHeard.map((field) => t(`voiceProfile.fieldNames.${field}`))),
            })}
          </p>
        )}

        <details className="rounded-xl bg-page p-3 text-sm">
          <summary className="min-h-touch cursor-pointer py-2 font-semibold text-ink">{t('voiceProfile.review.words')}</summary>
          <p className="mt-2 whitespace-pre-line text-ink">{result.transcript}</p>
        </details>

        <div className="flex flex-wrap gap-3 border-t border-line pt-4">
          <Button size="lg" disabled={selected.length === 0} onClick={fill}>
            {t('voiceProfile.review.fill')}
          </Button>
          <Button variant="secondary" size="lg" onClick={onRetry}>
            <RotateCcw aria-hidden className="size-4" />
            {t(guided ? 'guide.back' : 'voiceProfile.review.retry')}
          </Button>
        </div>
        <p className="text-xs text-muted">{t('voiceProfile.review.hint')}</p>
      </Card>
    </div>
  );
}
