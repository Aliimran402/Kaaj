import { Crop, FileBadge, ShieldCheck, Square, Sun } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FileUpload } from '../../components/FileUpload';
import { Alert, Card, ErrorAlert, SelectField, TextLink } from '../../components/ui';
import { useUploadDocument } from './api';
import { DOCUMENT_TYPES, type DocumentType } from './types';

const TIPS = [
  { key: 'flat', icon: Square },
  { key: 'light', icon: Sun },
  { key: 'corners', icon: Crop },
] as const;

/** Adding a licence or certificate: the type, then a photo (camera) or a file, with tips for a good photo. */
export function AddDocumentCard({ hasProfile, profileLoading }: { hasProfile: boolean; profileLoading: boolean }) {
  const { t } = useTranslation();
  const upload = useUploadDocument();
  const [type, setType] = useState<DocumentType | ''>('');
  const blocked = profileLoading || !hasProfile;

  return (
    <Card className="space-y-4">
      <h2 className="flex items-center gap-3 text-lg font-bold text-ink">
        <span className="grid size-10 place-items-center rounded-lg bg-brand-soft text-brand">
          <FileBadge aria-hidden className="size-5" />
        </span>
        {t('documents.add.title')}
      </h2>

      {!profileLoading && !hasProfile && (
        <Alert tone="warning">
          <p>{t('documents.needProfile')}</p>
          <TextLink to="/seeker/profile/edit">{t('documents.createProfile')}</TextLink>
        </Alert>
      )}

      <SelectField
        label={t('documents.add.type')}
        value={type}
        disabled={blocked}
        onChange={(event) => setType(event.target.value as DocumentType)}
      >
        <option value="" disabled>{t('documents.add.chooseType')}</option>
        {DOCUMENT_TYPES.map((documentType) => (
          <option key={documentType} value={documentType}>
            {t(`credential.types.${documentType}`)}
          </option>
        ))}
      </SelectField>

      <FileUpload
        title={t('documents.add.uploadTitle')}
        hint={t('documents.add.uploadHint')}
        disabled={blocked || !type}
        busy={upload.isPending}
        onFile={(file) => { if (type) upload.mutate({ type, file }); }}
      />
      <ErrorAlert error={upload.error} />
      {upload.isSuccess && <Alert tone="success">{t('documents.add.uploaded')}</Alert>}

      <div>
        <p className="text-sm font-semibold text-ink">{t('documents.add.tipsTitle')}</p>
        <ul className="mt-2 space-y-1.5 text-sm text-ink">
          {TIPS.map(({ key, icon: Icon }) => (
            <li key={key} className="flex items-start gap-2">
              <Icon aria-hidden className="mt-0.5 size-4 shrink-0 text-brand" />
              {t(`documents.add.tips.${key}`)}
            </li>
          ))}
        </ul>
      </div>

      <p className="flex items-start gap-2 rounded-lg bg-brand-soft p-3 text-xs text-ink">
        <ShieldCheck aria-hidden className="mt-0.5 size-4 shrink-0 text-brand" />
        {t('documents.add.privacy')}
      </p>
    </Card>
  );
}
