import { CalendarDays } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, Card, ErrorAlert, TextField } from '../../components/ui';
import { formatDay } from '../../lib/format';
import { useFieldErrorText } from '../auth/formErrors';
import { useSetDeadline } from './api';
import { deadlineProblem, deadlineRange } from './deadline';
import type { Notice } from './notices';
import { EXPIRY_DAYS, MAX_OPEN_DAYS, type Job } from './types';

/**
 * View: the last day to apply of a draft, live or paused post, set, changed or removed without opening the whole
 * form. A live post then closes at the end of that day; without a date, 30 days after it was first published.
 */
export function JobDeadline({ job, onDone }: { job: Job; onDone: (notice: Notice) => void }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const fieldError = useFieldErrorText();
  const setDeadline = useSetDeadline();
  const [openedAt] = useState(() => new Date()); // for the date box's first and last day
  const [day, setDay] = useState(job.deadline ?? '');
  const [problem, setProblem] = useState<string | null>(null);
  const range = deadlineRange(job, openedAt);
  const saved = job.deadline ?? '';

  function save(next: string) {
    if (setDeadline.isPending) return;
    const found = deadlineProblem(next, job, new Date());
    setProblem(found);
    if (found) return;
    setDeadline.mutate(
      { id: job.id, deadline: next || null },
      {
        onSuccess: (changed) => {
          setDay(changed.deadline ?? '');
          onDone(changed.deadline ? 'deadlineSaved' : 'deadlineRemoved');
        },
      },
    );
  }

  return (
    <Card className="space-y-4">
      <h2 className="flex items-center gap-2 font-bold text-ink">
        <CalendarDays aria-hidden className="size-5 text-brand" />
        {t('employerJobs.deadline.title')}
      </h2>
      <p className="text-sm text-ink">
        {job.deadline
          ? t('employerJobs.deadline.current', { date: formatDay(job.deadline, language) })
          : t('employerJobs.deadline.none', { days: EXPIRY_DAYS })}
      </p>
      <form
        onSubmit={(event) => {
          event.preventDefault();
          save(day);
        }}
        noValidate
        className="space-y-3"
      >
        <TextField
          label={t('employerJobs.form.deadline')}
          type="date"
          min={range.min}
          max={range.max}
          value={day}
          onChange={(event) => {
            setDay(event.target.value);
            setProblem(null);
          }}
          hint={t('employerJobs.deadline.hint', { max: MAX_OPEN_DAYS })}
          error={fieldError(problem ? { type: 'deadline', message: problem } : undefined)}
        />
        <div className="flex flex-wrap gap-2">
          <Button
            type="submit"
            variant="secondary"
            loading={setDeadline.isPending && setDeadline.variables.deadline !== null}
            disabled={day === '' || day === saved}
          >
            {t('employerJobs.deadline.save')}
          </Button>
          {job.deadline && (
            <Button
              variant="ghost"
              loading={setDeadline.isPending && setDeadline.variables.deadline === null}
              onClick={() => save('')}
            >
              {t('employerJobs.deadline.remove')}
            </Button>
          )}
        </div>
      </form>
      <ErrorAlert error={setDeadline.error} />
    </Card>
  );
}
