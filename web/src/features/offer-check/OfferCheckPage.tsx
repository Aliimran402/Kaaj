import { ArrowLeft, FileText, Image, LockKeyhole, ScanSearch, ShieldCheck } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, Card, Container, ErrorAlert, PageBanner, TextAreaField, TextLink } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { useOfferCheck, useOfferSettings, type Answer, type Assessment } from './api';
import { offerDetails } from './details';
import { Result } from './Result';
import { Screenshot } from './Screenshot';

export function OfferCheckPage() {
  const { t, i18n } = useTranslation();
  usePageTitle(t('offer.title'));
  const settings = useOfferSettings();
  const check = useOfferCheck();
  const [picture, setPicture] = useState(false);
  const [text, setText] = useState('');
  const [preview, setPreview] = useState<{ url: string; verifyAmount: boolean }>();
  const scanned = !!preview;
  const [ai, setAi] = useState(false);
  const [result, setResult] = useState<Assessment>();
  const max = settings.data?.maxLength ?? 3000;
  const long = text.length > max;
  const details = offerDetails(long ? '' : text);
  const enabled = ai && settings.data?.aiEnabled === true;
  const editor = useRef<HTMLTextAreaElement>(null);
  const summary = useRef<HTMLHeadingElement>(null);

  useEffect(() => () => {
    if (preview) URL.revokeObjectURL(preview.url);
  }, [preview]);

  useEffect(() => {
    if (result) summary.current?.focus();
    else if (scanned) editor.current?.focus();
  }, [result, scanned]);

  function reset(erase: boolean) {
    check.reset();
    setResult(undefined);
    if (erase) {
      setText('');
      setPreview(undefined);
      setAi(false);
    }
    requestAnimationFrame(() => editor.current?.focus());
  }

  function submit(answer: Answer | null) {
    if (!text.trim() || long || check.isPending) return;
    check.mutate({ text, useAi: enabled, answer }, { onSuccess: setResult });
  }

  return (
    <>
      <PageBanner title={t('offer.title')} subtitle={t('offer.subtitle')} />
      <Container className="workspace lg:grid-cols-[minmax(0,1fr)_19rem]">
        <Card className="min-w-0 space-y-5">
          {result ? (
            <>
              <Result result={result} text={text} scanned={scanned} onAnswer={submit}
                busy={check.isPending} summary={summary} />
              <ErrorAlert error={check.error} />
              <div className="flex flex-wrap gap-2 border-t border-line pt-4">
                <Button variant="secondary" disabled={check.isPending} onClick={() => reset(false)}>
                  <ArrowLeft aria-hidden className="size-4" />{t('offer.edit')}
                </Button>
                <Button disabled={check.isPending} onClick={() => reset(true)}>{t('offer.another')}</Button>
              </div>
            </>
          ) : (
            <>
              <div role="group" aria-label={t('offer.method')} className="grid grid-cols-2 gap-1 rounded-xl bg-brand-soft p-1">
                {[false, true].map((isPicture) => {
                  const Icon = isPicture ? Image : FileText;
                  return (
                    <button key={String(isPicture)} type="button" aria-pressed={isPicture === picture}
                      disabled={check.isPending} onClick={() => setPicture(isPicture)}
                      className="focus-ring flex min-h-touch items-center justify-center gap-2 rounded-control px-2 py-1 text-sm font-semibold text-muted hover:text-brand aria-pressed:bg-white aria-pressed:text-brand">
                      <Icon className="size-4 shrink-0" aria-hidden />
                      {isPicture ? t('offer.picture') : t('offer.message')}
                    </button>
                  );
                })}
              </div>
              {picture ? (
                <Screenshot onRead={(words, covered, verifyAmount) => {
                  setText(words);
                  setAi(false);
                  setPreview({ url: URL.createObjectURL(covered), verifyAmount });
                  setPicture(false);
                  check.reset();
                  requestAnimationFrame(() => editor.current?.focus());
                }} />
              ) : (
                <form className="space-y-4" onSubmit={(event) => { event.preventDefault(); submit(null); }}>
                  {preview && (
                    <details open={preview.verifyAmount} className="text-sm">
                      <summary className="focus-ring min-h-touch cursor-pointer content-center font-semibold text-brand">
                        {t('offer.compare')}
                      </summary>
                      {preview.verifyAmount && <p role="status" className="mb-2 text-warning">{t('offer.disagreement')}</p>}
                      <img src={preview.url} alt={t('offer.preview')} className="mx-auto max-h-[42vh] max-w-full object-contain" />
                    </details>
                  )}
                  <TextAreaField label={scanned ? t('offer.review') : t('offer.label')}
                    ref={editor} disabled={check.isPending} value={text} rows={7}
                    autoComplete="off" spellCheck={false} dir="auto" placeholder={t('offer.placeholder')}
                    onChange={(event) => {
                      setText(event.target.value);
                      if (!event.target.value.trim()) setAi(false);
                      if (check.isError) check.reset();
                    }}
                    error={long ? t('offer.tooLong') : undefined}
                    hint={<span className="flex justify-between gap-4">
                      <span>{scanned ? t('offer.correct') : t('offer.hint')}</span>
                      <span className="shrink-0 tabular-nums">{formatNumber(text.length, i18n.language)}/{formatNumber(max, i18n.language)}</span>
                    </span>} />
                  {Object.values(details).some(Boolean) && (
                    <dl className="space-y-1 text-sm">
                      {(['pay', 'cost', 'deadline'] as const).map(key => details[key] && (
                        <div key={key} className="grid grid-cols-[6rem_minmax(0,1fr)] gap-3">
                          <dt className="font-semibold">{t(`offer.details.${key}`)}</dt>
                          <dd className="wrap-anywhere text-muted" dir="auto">{details[key]}</dd>
                        </div>
                      ))}
                    </dl>
                  )}
                  {settings.data?.aiEnabled && (
                    <label className="flex min-h-touch items-start gap-3 text-sm">
                      <input type="checkbox" className="focus-ring mt-0.5 size-5 shrink-0 accent-brand"
                        checked={ai} disabled={check.isPending} onChange={(e) => setAi(e.target.checked)} />
                      <span><strong>{t('offer.ai')}</strong> {t('offer.consent')}</span>
                    </label>
                  )}
                  <ErrorAlert error={check.error} />
                  <div className="flex flex-wrap gap-2">
                    <Button type="submit" size="lg" disabled={!text.trim() || long} loading={check.isPending}>
                      {!check.isPending && <ScanSearch className="size-5" aria-hidden />}
                      {check.isPending ? t('offer.checking') : t('offer.check')}
                    </Button>
                    {text && <Button variant="ghost" disabled={check.isPending} onClick={() => reset(true)}>{t('offer.clear')}</Button>}
                  </div>
                </form>
              )}
            </>
          )}
        </Card>
        <aside className="space-y-5 lg:pt-3">
          <section>
            <h2 className="flex items-center gap-2 font-bold">
              <LockKeyhole aria-hidden className="size-5 text-brand" />{t('offer.privacyTitle')}
            </h2>
            <p className="mt-2 text-sm text-muted">{t('offer.privacy')}</p>
          </section>
          <section className="border-t border-line pt-5">
            <h2 className="flex items-center gap-2 font-bold">
              <ShieldCheck className="size-5 text-brand" aria-hidden />{t('offer.safetyTitle')}
            </h2>
            <p className="mt-2 text-sm text-muted">{t('offer.safety')}</p>
          </section>
          <TextLink to="/jobs" className="inline-flex min-h-touch items-center gap-2 text-sm">
            {t('nav.findJobs')}
          </TextLink>
        </aside>
      </Container>
    </>
  );
}
