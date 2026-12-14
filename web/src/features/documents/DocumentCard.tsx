import { Award, ExternalLink, GraduationCap, LoaderCircle, Trash2, type LucideIcon } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FileUpload } from '../../components/FileUpload';
import { Alert, Badge, Button, Card, ErrorAlert, TextLink, type BadgeTone } from '../../components/ui';
import { formatDate, formatDay } from '../../lib/format';
import { useRemoveDocument, useRetakeDocument } from './api';
import { useCodeLabel } from './codes';
import type { DocumentStatus, DocumentType, SeekerDocument } from './types';
import { VerifiedSkillBadges } from './VerifiedSkillBadges';

const TONE: Record<DocumentStatus, BadgeTone> = {
  PENDING: 'brand',
  VERIFIED: 'success',
  NEEDS_REVIEW: 'warning',
  REJECTED: 'danger',
  EXPIRED: 'neutral',
};

const ICON: Record<DocumentType, LucideIcon> = {
  PRIVATE_VOCATIONAL_CERT: Award,
  PRIVATE_TRAINING_CERT: GraduationCap,
};

/** The status of a document, in its colour (and a spinner while it is being checked). */
export function DocumentStatusBadge({ status }: { status: DocumentStatus }) {
  const { t } = useTranslation();
  return (
    <Badge tone={TONE[status]}>
      {status === 'PENDING' && <LoaderCircle aria-hidden className="size-3.5 animate-spin" />}
      {t(`credential.status.${status}`)}
    </Badge>
  );
}

/** One of the job seeker's documents: its status, why, what to do next, and Remove. */
export function DocumentCard({ document }: { document: SeekerDocument }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const label = useCodeLabel();
  const retake = useRetakeDocument();
  const remove = useRemoveDocument();
  const [confirming, setConfirming] = useState(false);
  const Icon = ICON[document.type];

  return (
    <Card className="space-y-4">
      <div className="flex items-start gap-3">
        <span className="grid size-11 shrink-0 place-items-center rounded-lg bg-brand-soft text-brand">
          <Icon aria-hidden className="size-5" />
        </span>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="font-bold text-ink">{t(`credential.types.${document.type}`)}</h3>
            <DocumentStatusBadge status={document.status} />
          </div>
          <p className="text-sm break-all text-muted">
            {t('documents.list.addedOn', { date: formatDate(document.createdAt, language) })}
            {document.fileName ? ` · ${document.fileName}` : ''}
          </p>
        </div>
      </div>

      {document.status === 'PENDING' && <p className="text-sm text-ink">{t('documents.list.checking')}</p>}

      {document.status === 'VERIFIED' && (
        <div className="space-y-2">
          <VerifiedSkillBadges
            badges={[
              {
                documentId: document.id,
                type: document.type,
                codes: document.codes,
                category: document.category,
                expiresOn: document.expiresOn,
              },
            ]}
          />
          {document.expiresOn && (
            <p className="text-sm text-muted">
              {t('credential.validUntil', { date: formatDay(document.expiresOn, language) })}
            </p>
          )}
          {document.expiringSoon && <Alert tone="warning">{t('documents.list.expiringSoon')}</Alert>}
          {document.note && <AdminNote note={document.note === 'WRONG_TYPE' ? t('credential.reasons.WRONG_TYPE') : document.note} />}
        </div>
      )}

      {document.status === 'NEEDS_REVIEW' && (
        <div className="space-y-4">
          <Reasons document={document} />
          <div className="text-sm">
            <p className="font-semibold text-ink">{t('documents.list.whatNext')}</p>
            <ul className="mt-1 list-disc space-y-1 pl-5 text-ink">
              <li>{t('documents.list.nextRetake')}</li>
              {document.reasons.includes('NAME_MISMATCH') && (
                <li>
                  {t('documents.list.nextName')}{' '}
                  <TextLink to="/seeker/profile/edit">{t('documents.list.editProfile')}</TextLink>
                </li>
              )}
              <li>{t('documents.list.nextWait')}</li>
            </ul>
          </div>
          <FileUpload
            title={t('documents.list.retakeTitle')}
            hint={t('documents.list.retakeHint')}
            busy={retake.isPending}
            onFile={(file) => retake.mutate({ id: document.id, file })}
          />
          <ErrorAlert error={retake.error} />
        </div>
      )}

      {document.status === 'REJECTED' && (
        <div className="space-y-2">
          {document.note && <AdminNote note={document.note === "WRONG_TYPE" ? t("credential.reasons.WRONG_TYPE") : document.note} tone="danger" />}
          <p className="text-sm text-muted">{t('documents.list.rejectedHint')}</p>
        </div>
      )}

      {document.status === 'EXPIRED' && (
        <div className="space-y-2 text-sm">
          {document.codes.length > 0 && <p className="font-semibold text-ink">{label(document.codes, document.category)}</p>}
          {document.expiresOn && (
            <p className="text-muted">{t('documents.list.expiredAfter', { date: formatDay(document.expiresOn, language) })}</p>
          )}
          <p className="text-muted">{t('documents.list.expiredHint')}</p>
        </div>
      )}

      <div className="flex flex-wrap items-center gap-x-4 gap-y-2 border-t border-line pt-3">
        {document.fileUrl && (
          <a
            href={document.fileUrl}
            target="_blank"
            rel="noreferrer"
            className="focus-ring inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand underline underline-offset-2"
          >
            {t('documents.list.viewFile')}
            <ExternalLink aria-hidden className="size-4" />
          </a>
        )}
        {confirming ? (
          <div className="flex flex-wrap items-center gap-2">
            <p className="text-sm font-semibold text-ink">{t('documents.list.confirmRemove')}</p>
            <Button variant="danger" loading={remove.isPending} onClick={() => remove.mutate(document.id)}>
              {t('documents.list.confirmYes')}
            </Button>
            <Button variant="ghost" onClick={() => setConfirming(false)}>
              {t('documents.list.cancel')}
            </Button>
          </div>
        ) : (
          <Button variant="ghost" className="-ml-2 px-2 text-danger hover:bg-danger-soft" onClick={() => setConfirming(true)}>
            <Trash2 aria-hidden className="size-4" />
            {t('documents.list.remove')}
          </Button>
        )}
      </div>
      <ErrorAlert error={remove.error} />
    </Card>
  );
}

/** Why the automatic check didn't verify it, in plain words. */
function Reasons({ document }: { document: SeekerDocument }) {
  const { t } = useTranslation();
  return (
    <div className="space-y-2 rounded-xl border border-warning/30 bg-warning-soft p-4 text-sm">
      <ul className="list-disc space-y-1 pl-5 text-ink">
        {document.reasons.map((reason) => (
          <li key={reason}>{t(`credential.reasons.${reason}`)}</li>
        ))}
      </ul>
      {document.reasons.includes('NAME_MISMATCH') && document.readName && (
        <p className="font-medium text-ink">{t('documents.list.readName', { name: document.readName })}</p>
      )}
    </div>
  );
}

function AdminNote({ note, tone = 'neutral' }: { note: string; tone?: 'neutral' | 'danger' }) {
  const { t } = useTranslation();
  return (
    <div className={`rounded-xl border p-3 text-sm ${tone === 'danger' ? 'border-danger/30 bg-danger-soft' : 'border-line bg-page'}`}>
      <p className={`font-semibold ${tone === 'danger' ? 'text-danger' : 'text-ink'}`}>{t('documents.list.adminNote')}</p>
      <p className="mt-1 text-ink">{note}</p>
    </div>
  );
}
