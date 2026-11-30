import {
  ArrowLeft,
  CalendarDays,
  CircleCheck,
  CircleX,
  ExternalLink,
  FileBadge,
  Inbox,
  Mail,
  UserRound,
  type LucideIcon,
} from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Alert,
  Button,
  Card,
  Container,
  ErrorAlert,
  FieldMessage,
  PageBanner,
  SelectField,
  Spinner,
  TextAreaField,
  TextField,
} from '../../components/ui';
import type { Messages } from '../../i18n/bn';
import { formatDate, formatDay, formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { DocumentStatusBadge } from '../documents/DocumentCard';
import { certificateCode, licenceCode, licenceParts, parseCode, useCodeLabel } from '../documents/codes';
import {
  LICENCE_CLASSES,
  QUEUE_STATUSES,
  type AdminDocument,
  type CredentialReading,
  type LicenceClass,
  type QueueStatus,
} from '../documents/types';
import { useOccupations } from '../seeker-profile/api';
import { useDocumentCounts, useDocumentDecision, useDocumentQueue } from './api';

const QUICK_REASONS = ['unreadable', 'nameMismatch', 'expired', 'notADocument'] as const;
const ISO_DAY = /^\d{4}-\d{2}-\d{2}$/;

/** View: the admin's queue of job seekers' documents the rules couldn't verify, and the review panel beside it. */
export function AdminDocumentsPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  usePageTitle(t('adminDocuments.title'));
  const [status, setStatus] = useState<QueueStatus>('NEEDS_REVIEW');
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const queue = useDocumentQueue(status);
  const counts = useDocumentCounts();
  const items = queue.data?.pages.flatMap((page) => page.items) ?? [];
  const selected = items.find((item) => item.id === selectedId) ?? null;

  function chooseTab(tab: QueueStatus) {
    setStatus(tab);
    setSelectedId(null);
    setNotice(null);
  }

  return (
    <>
      <PageBanner title={t('adminDocuments.title')} subtitle={t('adminDocuments.subtitle')} />
      <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[22rem_minmax(0,1fr)] lg:items-start">
        {/* On phones the list and the selected document take turns; on wide screens they sit side by side. */}
        <Card className={`p-3 sm:p-4 ${selected ? 'max-lg:hidden' : ''}`}>
          <div role="group" aria-label={t('adminDocuments.queueLabel')} className="grid grid-cols-3 gap-1 rounded-xl bg-page p-1">
            {QUEUE_STATUSES.map((tab) => (
              <button
                key={tab}
                type="button"
                aria-pressed={status === tab}
                onClick={() => chooseTab(tab)}
                className={`focus-ring min-h-11 rounded-lg px-1 text-sm font-semibold transition-colors ${
                  status === tab ? 'bg-white text-brand shadow-sm' : 'text-muted hover:text-ink'
                }`}
              >
                {t(`adminDocuments.tabs.${tab}`)}{' '}
                <span className="font-normal">({formatNumber(counts.data?.[tab] ?? 0, language)})</span>
              </button>
            ))}
          </div>

          {notice && (
            <Alert tone="success" className="mt-3">
              <p>{notice}</p>
            </Alert>
          )}
          {queue.isPending && <Spinner />}
          {queue.isError && (
            <div className="mt-3">
              <ErrorAlert error={queue.error} />
            </div>
          )}
          {queue.isSuccess && items.length === 0 && (
            <p className="flex flex-col items-center gap-2 py-12 text-sm text-muted">
              <Inbox aria-hidden className="size-8" />
              {t('adminDocuments.empty')}
            </p>
          )}
          <ul className="mt-3 space-y-2">
            {items.map((document) => (
              <li key={document.id}>
                <button
                  type="button"
                  aria-current={selectedId === document.id || undefined}
                  onClick={() => {
                    setSelectedId(document.id);
                    setNotice(null);
                  }}
                  className={`focus-ring w-full rounded-xl border p-3 text-left transition-colors ${
                    selectedId === document.id ? 'border-brand bg-brand-soft' : 'border-line bg-white hover:border-brand/40'
                  }`}
                >
                  <span className="flex items-center justify-between gap-2">
                    <span className="truncate font-semibold text-ink">
                      {document.profileName ?? document.ownerEmail ?? '—'}
                    </span>
                    <DocumentStatusBadge status={document.status} />
                  </span>
                  <span className="mt-1 block text-xs text-muted">
                    {t(`credential.types.${document.type}`)} · {t('adminDocuments.uploaded')}:{' '}
                    {formatDate(document.createdAt, language)}
                  </span>
                </button>
              </li>
            ))}
          </ul>
          {queue.hasNextPage && (
            <Button
              variant="ghost"
              className="mt-2 w-full"
              loading={queue.isFetchingNextPage}
              onClick={() => void queue.fetchNextPage()}
            >
              {t('common.loadMore')}
            </Button>
          )}
        </Card>

        {selected ? (
          <ReviewPanel
            // A retake keeps the id, so the version is part of the key: the panel starts afresh with the new document
            key={`${selected.id}:${selected.updatedAt}`}
            document={selected}
            onBack={() => setSelectedId(null)}
            onDone={(message) => {
              setNotice(message);
              setSelectedId(null);
            }}
          />
        ) : (
          <Card className="flex flex-col items-center gap-3 py-16 text-center text-muted max-lg:hidden">
            <FileBadge aria-hidden className="size-10" />
            <p>{t('adminDocuments.select')}</p>
          </Card>
        )}
      </Container>
    </>
  );
}

/** The starting values of the decision form: what the rules suggested, or what Gemini read. */
function initialDecision(document: AdminDocument) {
  const { classes, professional } = licenceParts(document.codes);
  const trade = document.codes.map(parseCode).find((code) => code?.kind === 'certificate');
  const readExpiry = document.reading?.expiryDate ?? '';
  return {
    classes,
    professional: classes.length > 0 ? professional : document.reading?.licenceType === 'PROFESSIONAL',
    trade: trade?.kind === 'certificate' ? trade.trade : '',
    expiresOn: document.expiresOn ?? (ISO_DAY.test(readExpiry) ? readExpiry : ''),
  };
}

function ReviewPanel({
  document,
  onBack,
  onDone,
}: {
  document: AdminDocument;
  onBack: () => void;
  onDone: (message: string) => void;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const english = language === 'en';
  const label = useCodeLabel();
  const decide = useDocumentDecision();
  const occupations = useOccupations();
  const isLicence = document.type === 'DRIVING_LICENCE';
  // A retake keeps the photo's address: the version makes the browser load the new one
  const photoUrl = document.fileUrl && `${document.fileUrl}?v=${encodeURIComponent(document.updatedAt)}`;
  const start = initialDecision(document);
  const [classes, setClasses] = useState<LicenceClass[]>(start.classes);
  const [professional, setProfessional] = useState(start.professional);
  const [trade, setTrade] = useState(start.trade);
  const [expiresOn, setExpiresOn] = useState(start.expiresOn);
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState<{ codes?: string; expiry?: string; note?: string }>({});

  function codes(): string[] {
    if (isLicence) return classes.map((licenceClass) => licenceCode(licenceClass, professional));
    return trade ? [certificateCode(trade)] : [];
  }

  function toggleClass(licenceClass: LicenceClass) {
    setClasses((current) =>
      current.includes(licenceClass) ? current.filter((item) => item !== licenceClass) : [...current, licenceClass],
    );
    setErrors((current) => ({ ...current, codes: undefined }));
  }

  function verify() {
    if (decide.isPending) return;
    const found: typeof errors = {};
    if (codes().length === 0) found.codes = t('adminDocuments.codesRequired');
    if (isLicence && !expiresOn) found.expiry = t('adminDocuments.expiryRequired');
    setErrors(found);
    if (found.codes || found.expiry) return;
    decide.mutate(
      { id: document.id, decision: 'VERIFIED', note: note.trim() || null, codes: codes(), expiresOn: expiresOn || null },
      { onSuccess: () => onDone(t('adminDocuments.verified')) },
    );
  }

  function reject() {
    if (decide.isPending) return;
    if (!note.trim()) {
      setErrors({ note: t('adminDocuments.noteRequired') });
      return;
    }
    decide.mutate(
      { id: document.id, decision: 'REJECTED', note: note.trim(), codes: [], expiresOn: null },
      { onSuccess: () => onDone(t('adminDocuments.rejected')) },
    );
  }

  return (
    <Card className="space-y-6">
      <Button variant="ghost" className="-mt-2 -ml-2 px-2 lg:hidden" onClick={onBack}>
        <ArrowLeft aria-hidden className="size-4" />
        {t('adminDocuments.back')}
      </Button>

      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-xl font-bold break-words text-ink">{t(`credential.types.${document.type}`)}</h2>
          {document.status === 'VERIFIED' && (
            <p className="font-medium text-success">{label(document.codes, document.category)}</p>
          )}
        </div>
        <DocumentStatusBadge status={document.status} />
      </div>

      <dl className="grid gap-4 text-sm sm:grid-cols-2">
        <Info icon={UserRound} label={t('adminDocuments.profileName')} value={document.profileName} />
        <Info icon={Mail} label={t('adminDocuments.account')} value={document.ownerEmail} />
        <Info icon={CalendarDays} label={t('adminDocuments.uploaded')} value={formatDate(document.createdAt, language)} />
      </dl>

      {document.reasons.length > 0 && (
        <section aria-labelledby="reasons-heading" className="rounded-xl border border-warning/30 bg-warning-soft p-4 text-sm">
          <h3 id="reasons-heading" className="font-bold text-ink">
            {t('adminDocuments.rulesTitle')}
          </h3>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-ink">
            {document.reasons.map((reason) => (
              <li key={reason}>{t(`credential.reasons.${reason}`)}</li>
            ))}
          </ul>
          {document.nameScore != null && (
            <p className="mt-2 font-medium text-ink">
              {t('adminDocuments.nameScore', { percent: formatNumber(Math.round(document.nameScore * 100), language) })}
            </p>
          )}
        </section>
      )}

      <div className="grid gap-6 xl:grid-cols-2">
        <section aria-labelledby="photo-heading">
          <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
            <h3 id="photo-heading" className="font-bold text-ink">
              {t('adminDocuments.photo')}
            </h3>
            {photoUrl && (
              <a
                href={photoUrl}
                target="_blank"
                rel="noreferrer"
                className="focus-ring inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand underline underline-offset-2"
              >
                {t('adminDocuments.openPhoto')}
                <ExternalLink aria-hidden className="size-4" />
              </a>
            )}
          </div>
          {photoUrl ? (
            document.fileIsPdf ? (
              <iframe
                title={document.fileName ?? t('adminDocuments.photo')}
                src={photoUrl}
                className="h-96 w-full rounded-xl border border-line"
              />
            ) : (
              <img
                src={photoUrl}
                alt={document.fileName ?? t('adminDocuments.photo')}
                className="max-h-96 w-full rounded-xl border border-line bg-page object-contain"
              />
            )
          ) : (
            <p className="text-sm text-muted">{t('adminDocuments.photoDeleted')}</p>
          )}
        </section>

        <section aria-labelledby="reading-heading">
          <h3 id="reading-heading" className="mb-2 font-bold text-ink">
            {t('adminDocuments.readingTitle')}
          </h3>
          {document.reading ? (
            <ReadingTable reading={document.reading} />
          ) : (
            <p className="text-sm text-muted">{t('adminDocuments.notRead')}</p>
          )}
        </section>
      </div>

      {document.note && (
        <Alert tone={document.status === 'REJECTED' ? 'error' : 'info'}>
          <p className="font-semibold">{t('adminDocuments.noteLabel')}</p>
          <p>{document.note}</p>
        </Alert>
      )}

      {document.status === 'NEEDS_REVIEW' && (
        <section aria-labelledby="decision-heading" className="space-y-4 border-t border-line pt-5">
          <h3 id="decision-heading" className="font-bold text-ink">
            {t('adminDocuments.decisionTitle')}
          </h3>
          {isLicence ? (
            <div className="space-y-3">
              <label className="flex min-h-11 items-center gap-3 text-sm font-semibold text-ink">
                <input
                  type="checkbox"
                  className="size-5 accent-brand"
                  checked={professional}
                  onChange={(event) => setProfessional(event.target.checked)}
                />
                {t('adminDocuments.professional')}
              </label>
              <fieldset>
                <legend className="mb-1.5 text-sm font-semibold text-ink">{t('adminDocuments.classesLabel')}</legend>
                <div className="flex flex-wrap gap-x-4">
                  {LICENCE_CLASSES.map((licenceClass) => (
                    <label key={licenceClass} className="flex min-h-11 items-center gap-2 text-sm text-ink">
                      <input
                        type="checkbox"
                        className="size-5 accent-brand"
                        checked={classes.includes(licenceClass)}
                        onChange={() => toggleClass(licenceClass)}
                      />
                      {t(`credential.classes.${licenceClass}`)}
                    </label>
                  ))}
                </div>
                {errors.codes && <FieldMessage>{errors.codes}</FieldMessage>}
              </fieldset>
            </div>
          ) : (
            <SelectField
              label={t('adminDocuments.tradeLabel')}
              className="sm:max-w-sm"
              value={trade}
              error={errors.codes}
              onChange={(event) => {
                setTrade(event.target.value);
                setErrors((current) => ({ ...current, codes: undefined }));
              }}
            >
              <option value="">{t('adminDocuments.chooseTrade')}</option>
              {(occupations.data ?? []).map((occupation) => (
                <option key={occupation.code} value={occupation.code}>
                  {english ? occupation.en : occupation.bn}
                </option>
              ))}
            </SelectField>
          )}
          <TextField
            type="date"
            label={t('adminDocuments.expiresOn')}
            optional={isLicence ? undefined : t('common.optional')}
            className="sm:max-w-xs"
            value={expiresOn}
            error={errors.expiry}
            onChange={(event) => {
              setExpiresOn(event.target.value);
              setErrors((current) => ({ ...current, expiry: undefined }));
            }}
          />
          <div>
            <p className="mb-2 text-sm font-semibold text-ink">{t('adminDocuments.quickReasonsLabel')}</p>
            <div className="flex flex-wrap gap-2">
              {QUICK_REASONS.map((key) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => {
                    setNote(t(`adminDocuments.quickReasons.${key}`));
                    setErrors((current) => ({ ...current, note: undefined }));
                  }}
                  className="focus-ring min-h-11 rounded-full border border-line-strong bg-white px-3 text-sm text-ink hover:bg-brand-soft"
                >
                  {t(`adminDocuments.quickReasons.${key}`)}
                </button>
              ))}
            </div>
          </div>
          <TextAreaField
            label={t('adminDocuments.noteLabel')}
            hint={t('adminDocuments.noteHint')}
            error={errors.note}
            maxLength={500}
            value={note}
            onChange={(event) => {
              setNote(event.target.value);
              setErrors((current) => ({ ...current, note: undefined }));
            }}
          />
          <ErrorAlert error={decide.error} />
          <div className="flex flex-col gap-3 sm:flex-row">
            <Button
              size="lg"
              loading={decide.isPending && decide.variables?.decision === 'VERIFIED'}
              disabled={decide.isPending && decide.variables?.decision === 'REJECTED'}
              onClick={verify}
            >
              <CircleCheck aria-hidden className="size-5" />
              {t('adminDocuments.verify')}
            </Button>
            <Button
              size="lg"
              variant="danger"
              loading={decide.isPending && decide.variables?.decision === 'REJECTED'}
              disabled={decide.isPending && decide.variables?.decision === 'VERIFIED'}
              onClick={reject}
            >
              <CircleX aria-hidden className="size-5" />
              {t('adminDocuments.reject')}
            </Button>
          </div>
        </section>
      )}
    </Card>
  );
}

/** What Gemini read, field by field, with how sure it was. */
function ReadingTable({ reading }: { reading: CredentialReading }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const confidence = reading.confidence;
  const kind =
    reading.kind === 'OTHER' ? t('adminDocuments.otherKind') : t(`credential.types.${reading.kind}`);
  const rows: { key: ReadingField; value: string; sure?: number | null }[] = [
    { key: 'kind', value: kind },
    { key: 'holderName', value: reading.holderName, sure: confidence?.holderName },
    { key: 'holderNameLatin', value: reading.holderNameLatin },
    { key: 'number', value: reading.number, sure: confidence?.number },
    { key: 'category', value: reading.category, sure: confidence?.category },
    { key: 'licenceType', value: t(`adminDocuments.licenceTypes.${reading.licenceType}`) },
    { key: 'issueDate', value: formatDay(reading.issueDate, language) || reading.issueDate, sure: confidence?.issueDate },
    { key: 'expiryDate', value: formatDay(reading.expiryDate, language) || reading.expiryDate, sure: confidence?.expiryDate },
  ];
  return (
    <dl className="divide-y divide-line rounded-xl border border-line text-sm">
      {rows.map(({ key, value, sure }) => (
        <div key={key} className="grid grid-cols-[8rem_minmax(0,1fr)] gap-3 px-3 py-2">
          <dt className="text-muted">{t(`adminDocuments.fields.${key}`)}</dt>
          <dd className="break-words text-ink">
            <span className="font-medium">{value || '—'}</span>
            {sure != null && (
              <span className={`ml-2 text-xs ${sure < 0.8 ? 'font-semibold text-warning' : 'text-muted'}`}>
                {t('adminDocuments.confidence', { percent: formatNumber(Math.round(sure * 100), language) })}
              </span>
            )}
          </dd>
        </div>
      ))}
    </dl>
  );
}

type ReadingField = keyof Messages['adminDocuments']['fields'];

function Info({ icon: Icon, label, value }: { icon: LucideIcon; label: string; value: string | null | undefined }) {
  return (
    <div className="flex items-start gap-2">
      <Icon aria-hidden className="mt-0.5 size-4 shrink-0 text-muted" />
      <div className="min-w-0">
        <dt className="text-xs text-muted">{label}</dt>
        <dd className="font-medium break-words text-ink">{value || '—'}</dd>
      </div>
    </div>
  );
}
