import { Camera, Trash2 } from 'lucide-react';
import { useRef, useState, type ChangeEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button, Card, ErrorAlert, FieldMessage } from '../../components/ui';
import { checkFile, PHOTO_MAX_MB, PHOTO_MEDIA_TYPES, type FileProblem } from '../../lib/files';
import { formatNumber } from '../../lib/format';
import { shrinkPhoto } from '../../lib/images';
import { useRemovePhoto, useUploadPhoto } from './api';
import { Avatar } from './parts';
import type { SeekerProfile } from './types';

/**
 * The edit page's side card: the photo with "Change photo", and how complete the saved profile is. A photo can only
 * be added once the profile has been saved (the server keeps it with the profile).
 */
export function PhotoCard({ profile, name }: { profile: SeekerProfile | null; name: string }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const input = useRef<HTMLInputElement>(null);
  const upload = useUploadPhoto();
  const remove = useRemovePhoto();
  const [problem, setProblem] = useState<FileProblem | null>(null);
  const [preparing, setPreparing] = useState(false);
  const busy = preparing || upload.isPending || remove.isPending;

  async function choose(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = ''; // so choosing the same file again still counts
    if (!file) return;
    remove.reset();
    setPreparing(true);
    const photo = await shrinkPhoto(file);
    setPreparing(false);
    const found = checkFile(photo, PHOTO_MEDIA_TYPES, PHOTO_MAX_MB);
    setProblem(found);
    if (!found) upload.mutate(photo);
  }

  const percent = profile?.completeness ?? 0;
  const nextTwo = (profile?.missing ?? []).slice(0, 2);
  const listFormat = new Intl.ListFormat(language === 'en' ? 'en' : 'bn', { type: 'conjunction' });

  return (
    <div id="photo" className="scroll-mt-6">
      <Card className="space-y-4">
        <div className="flex items-center gap-4">
          <Avatar photoUrl={profile?.photoUrl ?? null} name={name} size="md" />
          <div className="min-w-0">
            {name.trim() && <p className="truncate font-bold text-ink">{name}</p>}
            <div className="mt-1 flex flex-wrap gap-x-1">
              <Button
                variant="ghost"
                className="-ml-2 px-2"
                disabled={!profile}
                loading={preparing || upload.isPending}
                onClick={() => input.current?.click()}
              >
                {!(preparing || upload.isPending) && <Camera aria-hidden className="size-4" />}
                {profile?.photoUrl ? t('seekerProfile.photo.change') : t('seekerProfile.photo.add')}
              </Button>
              {profile?.photoUrl && (
                <Button variant="ghost" className="px-2 text-danger hover:bg-danger-soft" disabled={busy} onClick={() => remove.mutate()}>
                  <Trash2 aria-hidden className="size-4" />
                  {t('seekerProfile.photo.remove')}
                </Button>
              )}
            </div>
          </div>
        </div>
        <input
          ref={input}
          type="file"
          accept={PHOTO_MEDIA_TYPES.join(',')}
          className="sr-only"
          tabIndex={-1}
          aria-hidden
          disabled={!profile || busy}
          data-testid="photo-input"
          onChange={(event) => void choose(event)}
        />
        {!profile && <p className="text-sm text-muted">{t('seekerProfile.photo.saveFirst')}</p>}
        {profile && <p className="text-xs text-muted">{t('seekerProfile.photo.hint')}</p>}
        {problem && (
          <div role="alert">
            <FieldMessage>
              {problem === 'upload.wrongType' ? t('seekerProfile.photo.wrongType') : t(problem, { mb: formatNumber(PHOTO_MAX_MB, language) })}
            </FieldMessage>
          </div>
        )}
        <ErrorAlert error={upload.error ?? remove.error} />
        {upload.isSuccess && !problem && <Alert tone="success">{t('seekerProfile.photo.uploaded')}</Alert>}

        <div className="border-t border-line pt-4">
          <div className="flex items-center justify-between text-sm">
            <span className="text-muted">{t('seekerProfile.strength.completeness')}</span>
            <span className="font-bold text-brand">{formatNumber(percent, language)}%</span>
          </div>
          <div
            role="progressbar"
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={percent}
            aria-label={t('seekerProfile.strength.completeness')}
            className="mt-2 h-2 overflow-hidden rounded-full bg-brand-soft"
          >
            <div className="h-full rounded-full bg-brand transition-[width]" style={{ width: `${percent}%` }} />
          </div>
          {nextTwo.length > 0 && (
            <p className="mt-2 text-xs text-muted">
              {t('seekerProfile.strength.reach', {
                fields: listFormat.format(nextTwo.map(({ field }) => t(`seekerProfile.fields.${field}`))),
                percent: formatNumber(Math.min(100, percent + nextTwo.reduce((sum, item) => sum + item.points, 0)), language),
              })}
            </p>
          )}
        </div>
      </Card>
    </div>
  );
}
