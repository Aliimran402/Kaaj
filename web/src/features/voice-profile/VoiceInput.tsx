import { Keyboard, Mic, Square } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button, ErrorAlert, TextAreaField } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { useReadVoice } from './api';
import type { Question } from './interview';
import { useVoiceRecorder } from './recorder';
import { SpokenQuestion } from './SpokenQuestion';
import type { VoiceResult, VoiceSettings } from './types';
import { toWav } from './wav';

type Props = {
  language: 'bn' | 'en';
  settings?: VoiceSettings;
  question?: Question;
  onResult: (answer: VoiceResult) => void;
  onBusy: (busy: boolean) => void;
};

/** Both a single note and a guided answer use the same recording, typing and retry paths. */
export function VoiceInput({ language, settings, question, onResult, onBusy }: Props) {
  const { t, i18n } = useTranslation();
  const maxSeconds = settings?.maxSeconds ?? 90;
  const aiEnabled = settings?.aiEnabled === true;
  const recorder = useVoiceRecorder(language, maxSeconds);
  const read = useReadVoice();
  // The words follow what was heard until the job seeker edits them (null: not edited)
  const [edited, setEdited] = useState<string | null>(null);
  const words = edited ?? (recorder.state === 'done' ? recorder.transcript : '');
  const [typing, setTyping] = useState(false);
  const [preparing, setPreparing] = useState(false);

  const recording = recorder.state === 'recording';
  const busy = read.isPending || preparing || recorder.state === 'requesting';
  const showWords = Boolean(question || recorder.state === 'done' || typing || recorder.state === 'denied' || recorder.state === 'unsupported');
  const canUseAudio = edited === null && aiEnabled && recorder.audio != null;
  const canSend = words.trim().length > 0 || canUseAudio;
  useEffect(() => {
    onBusy(busy || recording);
    return () => onBusy(false);
  }, [busy, recording, onBusy]);

  async function submit() {
    if (busy || recording || !canSend) return;
    let audio: Blob | null = null;
    if (canUseAudio && recorder.audio) {
      setPreparing(true);
      audio = await toWav(recorder.audio).catch(() => null);
      setPreparing(false);
    }
    read.mutate({ audio, transcript: words, language, question }, {
      onSuccess: (answer) => {
        if (question && !answer.heard.length) return;
        recorder.reset();
        setEdited(null);
        read.reset();
        onResult(answer);
      },
    });
  }

  return (
    <>
      {question && <SpokenQuestion question={question} language={language} disabled={busy || recording} />}
      {recorder.state !== 'unsupported' && (
        <div className={question ? 'grid grid-cols-[auto_1fr] items-center gap-x-4 gap-y-1' : 'flex flex-col items-center gap-3 py-4 text-center'}>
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
            disabled={busy}
            aria-label={recording ? t('voiceProfile.stop') : recorder.state === 'done' ? t('voiceProfile.again') : t('voiceProfile.record')}
            className={`focus-ring grid ${question ? 'row-span-2 size-14' : 'size-24'} place-items-center rounded-full text-white motion-safe:transition-colors ${
              recording ? 'bg-danger hover:brightness-95' : 'bg-brand hover:bg-brand-hover'
            }`}
          >
            {recording ? <Square aria-hidden className={question ? 'size-6' : 'size-9'} /> : <Mic aria-hidden className={question ? 'size-6' : 'size-10'} />}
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
          {(!question || recording) && (
            <div className="col-span-full h-2 w-full max-w-xs overflow-hidden rounded-full bg-brand-soft" aria-hidden>
              <div className="h-full bg-brand motion-safe:transition-[width]" style={{ width: `${(recorder.seconds / maxSeconds) * 100}%` }} />
            </div>
          )}
        </div>
      )}

      {recorder.state === 'denied' && <Alert tone="warning">{t('voiceProfile.denied')}</Alert>}
      {recorder.state === 'unsupported' && <Alert tone="warning">{t('voiceProfile.unsupported')}</Alert>}
      {!recorder.speechSupported && recorder.state !== 'unsupported' && !aiEnabled && (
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
          label={t(question ? 'guide.answer' : 'voiceProfile.wordsLabel')}
          disabled={busy || recording}
          hint={question ? t('guide.hint') : undefined}
          rows={question ? 2 : 5}
          maxLength={3000}
          placeholder={question ? undefined : t(`voiceProfile.example.${language}`)}
          value={words}
          onChange={(event) => setEdited(event.target.value)}
        />
      ) : (
        !recording && (
          <Button variant="secondary" className="w-full" onClick={() => setTyping(true)}>
            <Keyboard aria-hidden className="size-4" />
            {t('voiceProfile.typeInstead')}
          </Button>
        )
      )}

      <ErrorAlert error={read.error} />
      {question && read.data?.heard.length === 0 && <Alert tone="warning">{t('guide.unclear')}</Alert>}
      {showWords && (
        <Button size="lg" className="w-full sm:w-auto" disabled={!canSend || recording || busy} loading={read.isPending || preparing} onClick={() => void submit()}>
          {read.isPending || preparing ? t('voiceProfile.reading') : t(question ? 'guide.next' : 'voiceProfile.read')}
        </Button>
      )}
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
