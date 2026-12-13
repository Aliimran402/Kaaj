import { ArrowLeft, Keyboard, Mic, ShieldCheck, Square } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router';
import { Alert, Button, Card, Container, ErrorAlert, PageBanner, Spinner, TextAreaField } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useSeekerProfile } from '../seeker-profile/api';
import { useReadVoice, useVoiceSettings } from './api';
import { useVoiceRecorder } from './recorder';
import { VoiceReview } from './VoiceReview';
import { toWav } from './wav';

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
  const maxSeconds = settings.data?.maxSeconds ?? 90;
  const recorder = useVoiceRecorder(language, maxSeconds);
  const read = useReadVoice();
  // The words follow what was heard until the job seeker edits them (null: not edited)
  const [edited, setEdited] = useState<string | null>(null);
  const words = edited ?? (recorder.state === 'done' ? recorder.transcript : '');
  const [typing, setTyping] = useState(false);
  const [preparing, setPreparing] = useState(false);

  async function submit() {
    if (read.isPending || preparing) return;
    let audio: Blob | null = null;
    if (settings.data?.aiEnabled && recorder.audio) {
      setPreparing(true);
      audio = await toWav(recorder.audio).catch(() => null); // the words alone still work
      setPreparing(false);
    }
    read.mutate({ audio, transcript: words, language });
  }

  function retry() {
    read.reset();
    recorder.reset();
    setEdited(null);
    setTyping(false);
  }

  if (settings.isPending || profile.isPending) return <Spinner />;
  const recording = recorder.state === 'recording';
  const showWords = recorder.state === 'done' || typing || recorder.state === 'denied' || recorder.state === 'unsupported';
  const canSend = words.trim().length > 0 || (settings.data?.aiEnabled === true && recorder.audio != null);

  return (
    <>
      <PageBanner title={t('voiceProfile.title')} subtitle={t('voiceProfile.subtitle')}>
        <Link
          to={profile.data ? '/seeker/profile' : '/seeker/profile/edit'}
          className="focus-ring mt-3 inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand"
        >
          <ArrowLeft aria-hidden className="size-4" />
          {profile.data ? t('seekerProfile.backToProfile') : t('voiceProfile.backToForm')}
        </Link>
      </PageBanner>
      <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[minmax(0,1fr)_20rem] lg:items-start">
        {read.data ? (
          <VoiceReview result={read.data} profile={profile.data ?? null} onRetry={retry} />
        ) : (
          <Card className="space-y-5">
            <fieldset disabled={recording}>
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
                    <span className="rounded-lg border border-line-strong bg-white px-4 py-2 text-sm font-semibold text-ink peer-checked:border-brand peer-checked:bg-brand-soft peer-checked:text-brand peer-focus-visible:outline-2 peer-focus-visible:outline-brand">
                      {t(`voiceProfile.language.${code}`)}
                    </span>
                  </label>
                ))}
              </div>
            </fieldset>

            {/* The big button */}
            {recorder.state !== 'unsupported' && (
              <div className="flex flex-col items-center gap-3 py-4 text-center">
                <button
                  type="button"
                  onClick={() => {
                    if (recording) {
                      recorder.stop();
                    } else {
                      setEdited(null);
                      void recorder.start();
                    }
                  }}
                  aria-label={recording ? t('voiceProfile.stop') : recorder.state === 'done' ? t('voiceProfile.again') : t('voiceProfile.record')}
                  className={`focus-ring grid size-24 place-items-center rounded-full text-white shadow-lg transition-colors ${
                    recording ? 'animate-pulse bg-danger hover:bg-danger/90' : 'bg-brand hover:bg-brand-hover'
                  }`}
                >
                  {recording ? <Square aria-hidden className="size-9" /> : <Mic aria-hidden className="size-10" />}
                </button>
                <p className="font-semibold text-ink" aria-live="polite">
                  {recording
                    ? t('voiceProfile.recording')
                    : recorder.state === 'done'
                      ? t('voiceProfile.again')
                      : t('voiceProfile.record')}
                </p>
                <p className="text-sm text-muted tabular-nums">
                  {t('voiceProfile.timer', { elapsed: clock(recorder.seconds, i18n.resolvedLanguage ?? 'bn'), max: clock(maxSeconds, i18n.resolvedLanguage ?? 'bn') })}
                </p>
                <div className="h-2 w-full max-w-xs overflow-hidden rounded-full bg-brand-soft" aria-hidden>
                  <div className="h-full bg-brand transition-[width]" style={{ width: `${(recorder.seconds / maxSeconds) * 100}%` }} />
                </div>
              </div>
            )}

            {recorder.state === 'denied' && <Alert tone="warning">{t('voiceProfile.denied')}</Alert>}
            {recorder.state === 'unsupported' && <Alert tone="warning">{t('voiceProfile.unsupported')}</Alert>}
            {!recorder.speechSupported && recorder.state !== 'unsupported' && !settings.data?.aiEnabled && (
              <Alert tone="info">{t('voiceProfile.noSpeech')}</Alert>
            )}

            {recording && recorder.speechSupported && (
              <div className="rounded-xl border border-line bg-page p-3" aria-live="polite">
                <p className="text-xs font-semibold text-muted">{t('voiceProfile.liveWords')}</p>
                <p className="mt-1 min-h-12 text-ink">{recorder.transcript || t('voiceProfile.listening')}</p>
              </div>
            )}

            {recorder.state === 'done' && recorder.audio && <Playback recording={recorder.audio} />}

            {showWords ? (
              <TextAreaField
                label={t('voiceProfile.wordsLabel')}
                rows={5}
                maxLength={3000}
                placeholder={t(`voiceProfile.example.${language}`)}
                value={words}
                onChange={(event) => setEdited(event.target.value)}
              />
            ) : (
              !recording && (
                <Button variant="ghost" className="-ml-2 px-2" onClick={() => setTyping(true)}>
                  <Keyboard aria-hidden className="size-4" />
                  {t('voiceProfile.typeInstead')}
                </Button>
              )
            )}

            <ErrorAlert error={read.error} />
            {showWords && (
              <Button size="lg" className="w-full sm:w-auto" disabled={!canSend} loading={read.isPending || preparing} onClick={() => void submit()}>
                {read.isPending || preparing ? t('voiceProfile.reading') : t('voiceProfile.read')}
              </Button>
            )}
          </Card>
        )}

        <aside className="space-y-4">
          <Card className="space-y-3">
            <h2 className="font-bold text-ink">{t('voiceProfile.tips.title')}</h2>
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
          <div className="rounded-2xl border border-brand/15 bg-brand-soft p-4 text-sm text-ink">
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

/** The recording to listen to again; its address is released when it changes or the page closes. */
function Playback({ recording }: { recording: Blob }) {
  const { t } = useTranslation();
  const url = useMemo(() => URL.createObjectURL(recording), [recording]);
  useEffect(() => () => URL.revokeObjectURL(url), [url]);
  return (
    <audio controls src={url} className="w-full" aria-label={t('voiceProfile.playback')}>
      <track kind="captions" />
    </audio>
  );
}

/** 75 → "1:15", in Bangla digits in Bangla. */
function clock(seconds: number, language: string): string {
  const minutes = Math.floor(seconds / 60);
  const rest = seconds % 60;
  return `${formatNumber(minutes, language)}:${formatNumber(rest, language, { minimumIntegerDigits: 2 })}`;
}
