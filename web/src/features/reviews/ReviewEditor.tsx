import { Star } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button, ErrorAlert } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { scores, useSaveReview, type Review } from './api';

export function ReviewEditor({ businessId, own }: { businessId: string; own: Review | null }) {
  const { t, i18n } = useTranslation();
  const [mode, setMode] = useState<'idle' | 'edit' | 'delete'>('idle');
  const [rating, setRating] = useState(0);
  const [comment, setComment] = useState('');
  const mutation = useSaveReview(businessId);
  const valid = rating > 0 && Array.from(comment.trim()).length >= 10;
  const number = (n: number) => formatNumber(n, i18n.resolvedLanguage ?? 'bn');

  function close() {
    mutation.reset();
    setMode('idle');
  }

  if (mode === 'idle') {
    return (
      <div className="space-y-3">
        {mutation.isSuccess && <Alert tone="success">{t(mutation.variables ? 'reviews.saved' : 'reviews.removed')}</Alert>}
        <div className="flex flex-wrap gap-2">
          <Button onClick={() => {
            setRating(own?.rating ?? 0);
            setComment(own?.comment ?? '');
            setMode('edit');
          }}>
            {t(own ? 'reviews.edit' : 'reviews.reviewBusiness')}
          </Button>
          {own && <Button variant="danger" onClick={() => setMode('delete')}>{t('reviews.remove')}</Button>}
        </div>
      </div>
    );
  }

  const deleting = mode === 'delete';
  return (
    <form className="space-y-3" onSubmit={(event) => {
      event.preventDefault();
      if (mutation.isPending || (!deleting && !valid)) return;
      mutation.mutate(deleting ? null : { rating, comment: comment.trim() }, { onSuccess: () => setMode('idle') });
    }}>
      {deleting ? <p className="font-semibold">{t('reviews.confirm')}</p> : (
        <>
          <fieldset disabled={mutation.isPending}>
            <legend className="font-semibold">{t('reviews.rating')}</legend>
            <div className="flex">
              {scores.map((n) => (
                <label key={n} className="grid size-11 cursor-pointer place-items-center">
                  <input type="radio" name="rating" required value={n} className="peer sr-only"
                    aria-label={t('reviews.outOf', { number: number(n) })}
                    checked={rating === n} onChange={() => setRating(n)} />
                  <Star aria-hidden className={`size-8 rounded peer-focus-visible:outline-2 peer-focus-visible:outline-brand ${
                    n <= rating ? 'fill-amber-400 text-amber-700' : 'text-muted hover:text-amber-700'
                  }`} />
                </label>
              ))}
            </div>
          </fieldset>
          <label htmlFor="review-comment" className="block font-semibold">{t('reviews.fields')}</label>
          <textarea id="review-comment" className="control focus-ring w-full border-field py-3" dir="auto" required
            rows={4} maxLength={600} value={comment} disabled={mutation.isPending} aria-describedby="review-help"
            onChange={(event) => setComment(event.target.value)} />
          <p id="review-help" className="text-sm text-muted">{t('reviews.length')} {t('reviews.hint')}</p>
        </>
      )}
      <ErrorAlert error={mutation.error} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant={deleting ? 'danger' : 'primary'} loading={mutation.isPending} disabled={!deleting && !valid}>
          {t(deleting ? 'reviews.remove' : own ? 'reviews.update' : 'reviews.submit')}
        </Button>
        <Button variant="secondary" disabled={mutation.isPending} onClick={close}>{t('reviews.cancel')}</Button>
      </div>
    </form>
  );
}
