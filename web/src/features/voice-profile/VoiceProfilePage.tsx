import { ArrowLeft, MessagesSquare, ShieldCheck } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Button, Card, Container, ErrorAlert, PageBanner, SelectField, Spinner } from '../../components/ui';
import { usePageTitle } from '../../lib/usePageTitle';
import { useSeekerProfile } from '../seeker-profile/api';
import { useVoiceSettings } from './api';
import { QUESTIONS, useInterview, type Question } from './interview';
import type { VoiceResult } from './types';
import { VoiceInput } from './VoiceInput';
import { VoiceReview } from './VoiceReview';

const TIPS = ['name', 'work', 'years', 'area', 'wage', 'shift', 'education'] as const;

/**
 * View: fill the profile by voice (M3-3). The job seeker records up to 90 seconds in Bangla or English; Chrome writes
 * the words as they speak. Kaaj reads them (with Gemini when there is a key, which also listens to the recording),
 * and the job seeker reviews the suggestions before they go into the profile form.
 */
export function VoiceProfilePage() {
  const { t, i18n } = useTranslation();
  usePageTitle(t('voiceProfile.title'));
  const settings = useVoiceSettings();
  const profile = useSeekerProfile();
  const [language, setLanguage] = useState<'bn' | 'en'>(i18n.resolvedLanguage === 'en' ? 'en' : 'bn');
  const [guided, setGuided] = useState(false);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<VoiceResult | null>(null);
  const interview = useInterview(profile.data ?? null);
  const { draft, question, valueText } = interview;
  const review = guided ? interview.review && draft : note;

  if (settings.isPending || profile.isPending) return <Spinner />;
  if (profile.isError) {
    return (
      <Container className="py-6">
        <ErrorAlert error={profile.error}>
          <Button onClick={() => void profile.refetch()}>{t('common.tryAgain')}</Button>
        </ErrorAlert>
      </Container>
    );
  }

  return (
    <>
      <PageBanner title={t('voiceProfile.title')} subtitle={t(guided ? 'guide.subtitle' : 'voiceProfile.subtitle')}>
        <Link
          to={profile.data ? '/seeker/profile' : '/seeker/profile/edit'}
          className="focus-ring mt-3 inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand"
        >
          <ArrowLeft aria-hidden className="size-4" />
          {profile.data ? t('seekerProfile.backToProfile') : t('voiceProfile.backToForm')}
        </Link>
      </PageBanner>
      <Container className="workspace lg:grid-cols-[minmax(0,1fr)_20rem]">
        {review ? (
          <VoiceReview
            result={review}
            guided={guided}
            profile={profile.data}
            onRetry={() => guided ? interview.setReview(false) : setNote(null)}
          />
        ) : (
          <Card className={guided ? 'min-w-0 space-y-4' : 'min-w-0 space-y-5'}>
            {!guided && (
              <Button variant="secondary" className="w-full sm:w-auto" disabled={busy} onClick={() => setGuided(true)}>
                <MessagesSquare aria-hidden className="size-4" />{t('guide.start')}
              </Button>
            )}
            <fieldset disabled={busy}>
              <legend className="mb-2 text-sm font-semibold text-ink">{t('voiceProfile.language.label')}</legend>
              <div className="flex flex-wrap gap-2">
                {(['bn', 'en'] as const).map((code) => (
                  <label key={code} className="relative inline-flex min-h-11 cursor-pointer items-center">
                    <input
                      type="radio"
                      name="voice-language"
                      className="peer sr-only"
                      checked={language === code}
                      onChange={() => setLanguage(code)}
                    />
                    <span className="inline-flex min-h-touch items-center rounded-control border border-line-strong bg-white px-3 py-2 text-sm font-semibold text-ink peer-checked:border-brand peer-checked:bg-brand-soft peer-checked:text-brand peer-focus-visible:outline-2 peer-focus-visible:outline-brand">
                      {t(`voiceProfile.language.${code}`)}
                    </span>
                  </label>
                ))}
              </div>
            </fieldset>
            {guided && !question ? (
              <p role="status" className="font-semibold text-ink">{t('guide.ready')}</p>
            ) : (
              <VoiceInput
                key={guided ? question : 'note'}
                settings={settings.data}
                language={language}
                question={guided ? question : undefined}
                onResult={guided ? interview.accept : setNote}
                onBusy={setBusy}
              />
            )}
            {guided && (
              <fieldset disabled={busy} className="space-y-4 border-t border-line pt-3">
                <div className="flex flex-wrap gap-2">
                  {question && <Button variant="ghost" onClick={interview.skip}>{t('guide.skip')}</Button>}
                  {draft && (
                    <Button variant="secondary" onClick={() => interview.setReview(true)}>{t('guide.review')}</Button>
                  )}
                </div>
                <SelectField
                  label={t('guide.change')}
                  value={interview.editing ?? ''}
                  onChange={(e) => interview.setEditing((e.target.value || undefined) as Question | undefined)}
                >
                  <option value="">{t('guide.choose')}</option>
                  {QUESTIONS.map((field) => {
                    const current = valueText(field, draft?.fields) || valueText(field, profile.data);
                    return (
                      <option key={field} value={field}>
                        {t(`voiceProfile.fieldNames.${field}`)}{current ? ` · ${current}` : ''}
                      </option>
                    );
                  })}
                </SelectField>
                <Button variant="ghost" onClick={() => { interview.discard(); setGuided(false); }}>
                  {t('guide.cancel')}
                </Button>
              </fieldset>
            )}
          </Card>
        )}

        <aside className="min-w-0 space-y-4">
          {guided && !review && (
            <Card className="space-y-3">
              <h2 className="section-title">{t('guide.draft')}</h2>
              {draft ? (
                <dl className="divide-y divide-line" aria-live="polite">
                  {draft.heard.map((field) => (
                    <div key={field} className="py-2">
                      <dt className="text-sm text-muted">{t(`voiceProfile.fieldNames.${field}`)}</dt>
                      <dd className="font-semibold break-words">{valueText(field, draft.fields)}</dd>
                    </div>
                  ))}
                </dl>
              ) : <p className="text-sm text-muted">{t('guide.empty')}</p>}
            </Card>
          )}
          {!guided && (
            <Card className="space-y-3">
              <h2 className="section-title">{t('voiceProfile.tips.title')}</h2>
              <ul className="list-disc space-y-1 pl-5 text-sm text-ink">
                {TIPS.map((tip) => (
                  <li key={tip}>{t(`voiceProfile.tips.${tip}`)}</li>
                ))}
              </ul>
              <p className="rounded-lg bg-brand-soft p-3 text-sm text-ink">
                <span className="block text-xs font-semibold text-muted">{t('voiceProfile.exampleTitle')}</span>
                {t(`voiceProfile.example.${language}`)}
              </p>
            </Card>
          )}
          <div className="px-2 py-1 text-sm text-muted">
            <p className="flex items-center gap-2 font-bold">
              <ShieldCheck aria-hidden className="size-5 text-brand" />
              {t('voiceProfile.privacyTitle')}
            </p>
            <p className="mt-1">{settings.data?.aiEnabled ? t('voiceProfile.privacyAi') : t('voiceProfile.privacy')}</p>
          </div>
        </aside>
      </Container>
    </>
  );
}
