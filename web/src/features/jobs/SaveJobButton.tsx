import { Bookmark, BookmarkCheck } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '../../lib/api';
import { useSavedJob } from './api';

/**
 * View: the bookmark that saves a post for later, or removes it again. Only job seekers see it. The button keeps one
 * name ("Save …") and says whether the post is saved with aria-pressed; the visible text says "Saved".
 * `wide`: the full-width button of the job page; otherwise the small one of a card.
 * `onlyIfSaved`: a paused or closed post can't be saved (the server refuses), but a saved one can still be removed.
 */
export function SaveJobButton({
  jobId,
  title,
  wide = false,
  onlyIfSaved = false,
}: {
  jobId: string;
  title: string;
  wide?: boolean;
  onlyIfSaved?: boolean;
}) {
  const { t } = useTranslation();
  const save = useSavedJob(jobId);
  if (!save.canSave || (onlyIfSaved && !save.saved)) return null;
  const Icon = save.saved ? BookmarkCheck : Bookmark;
  const error = save.error ? (save.error instanceof ApiError ? save.error.message : t('errors.unknown')) : null;
  return (
    <div className={`flex flex-col gap-1 ${wide ? 'items-stretch' : 'items-end'}`}>
      <button
        type="button"
        aria-pressed={save.saved}
        aria-label={t('jobSearch.save.label', { title })}
        disabled={!save.ready}
        onClick={save.toggle}
        className={`focus-ring inline-flex items-center justify-center gap-1.5 rounded-lg border font-semibold transition-colors disabled:cursor-wait disabled:opacity-60 ${
          wide ? 'min-h-12 px-4 text-base' : 'min-h-11 px-3 text-sm'
        } ${
          save.saved
            ? 'border-brand bg-brand-soft text-brand hover:bg-white'
            : 'border-line-strong bg-white text-brand hover:bg-brand-soft'
        }`}
      >
        <Icon aria-hidden className={`size-4 shrink-0 ${save.saved ? 'fill-brand/15' : ''}`} />
        <span>{t(save.saved ? 'jobSearch.save.saved' : 'jobSearch.save.save')}</span>
      </button>
      {error && (
        <p role="alert" className={`max-w-56 text-xs font-medium text-danger ${wide ? '' : 'text-right'}`}>
          {error}
        </p>
      )}
    </div>
  );
}
