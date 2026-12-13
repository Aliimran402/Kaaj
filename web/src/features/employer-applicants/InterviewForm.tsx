import { CalendarClock } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, TextField } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import type { Interview } from '../applications/types';
import {
  addDays,
  checkInterview,
  dhakaToday,
  MAX_DAYS_AHEAD,
  MAX_PLACE,
  type InterviewErrors,
  type InterviewValues,
} from './interview';

/**
 * View: the interview call (M3-2): the day, the time and the place, which the job seeker sees on "My applications".
 * Checked here as the server checks it: not in the past, at most 60 days ahead, a place of 2 to 200 characters.
 */
export function InterviewForm({
  pending,
  onSubmit,
  onCancel,
}: {
  pending: boolean;
  onSubmit: (interview: Interview) => void;
  onCancel: () => void;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const titleId = useId();
  const today = dhakaToday();
  const [values, setValues] = useState<InterviewValues>({ date: addDays(today, 1), time: '10:00', place: '' });
  const [errors, setErrors] = useState<InterviewErrors>({});

  const change = (field: keyof InterviewValues) => (event: { target: { value: string } }) => {
    setValues((current) => ({ ...current, [field]: event.target.value }));
    setErrors((current) => ({ ...current, [field]: undefined }));
  };
  const message = (field: keyof InterviewValues) => {
    const key = errors[field];
    return key
      ? t(`applications.applicants.interview.errors.${key}`, { days: formatNumber(MAX_DAYS_AHEAD, language) })
      : undefined;
  };

  function submit(event: FormEvent) {
    event.preventDefault();
    const found = checkInterview(values);
    setErrors(found);
    if (Object.keys(found).length === 0) {
      onSubmit({ date: values.date, time: values.time.slice(0, 5), place: values.place.trim() });
    }
  }

  return (
    <form
      onSubmit={submit}
      noValidate
      aria-labelledby={titleId}
      className="space-y-3 rounded-xl border border-line bg-page p-4"
    >
      <div>
        <h4 id={titleId} className="flex items-center gap-2 font-semibold text-ink">
          <CalendarClock aria-hidden className="size-5 text-brand" />
          {t('applications.applicants.interview.title')}
        </h4>
        <p className="mt-1 text-sm text-muted">{t('applications.applicants.interview.hint')}</p>
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <TextField
          type="date"
          label={t('applications.applicants.interview.date')}
          value={values.date}
          min={today}
          max={addDays(today, MAX_DAYS_AHEAD)}
          onChange={change('date')}
          error={message('date')}
          required
        />
        <TextField
          type="time"
          label={t('applications.applicants.interview.time')}
          value={values.time}
          onChange={change('time')}
          error={message('time')}
          required
        />
      </div>
      <TextField
        label={t('applications.applicants.interview.place')}
        hint={t('applications.applicants.interview.placeHint')}
        value={values.place}
        maxLength={MAX_PLACE}
        onChange={change('place')}
        error={message('place')}
        required
      />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" loading={pending}>
          {t('applications.applicants.interview.send')}
        </Button>
        <Button variant="secondary" disabled={pending} onClick={onCancel}>
          {t('applications.applicants.interview.cancel')}
        </Button>
      </div>
    </form>
  );
}
