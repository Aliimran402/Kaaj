import { Plus, Trash2 } from 'lucide-react';
import { useFieldArray, useWatch, type Control, type FieldErrors, type UseFormRegister } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Button, TextAreaField, TextField } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { useFieldErrorText } from '../auth/formErrors';
import { emptyExperience, thisMonth, type ProfileFormValues } from './schema';
import { MAX_EXPERIENCES } from './types';

type Props = {
  control: Control<ProfileFormValues>;
  register: UseFormRegister<ProfileFormValues>;
  errors: FieldErrors<ProfileFormValues>;
};

/** The work history: one block per job, latest first; "I work here now" hides the end month. */
export function WorkHistoryFields({ control, register, errors }: Props) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const fieldError = useFieldErrorText();
  const { fields, prepend, remove } = useFieldArray({ control, name: 'experiences' });
  const current = useWatch({ control, name: 'experiences' });
  const latest = thisMonth();

  return (
    <div className="space-y-4">
      {fields.map((field, index) => {
        const jobErrors = errors.experiences?.[index];
        const isCurrent = current?.[index]?.current ?? false;
        return (
          <fieldset key={field.id} className="rounded-xl border border-line p-4">
            <legend className="px-1 text-sm font-semibold text-muted">
              {t('seekerProfile.form.jobNumber', { number: formatNumber(index + 1, language) })}
            </legend>
            <div className="grid gap-4 md:grid-cols-2">
              <TextField
                label={`${t('seekerProfile.form.jobTitle')} *`}
                placeholder={t('seekerProfile.form.jobTitlePlaceholder')}
                error={fieldError(jobErrors?.jobTitle)}
                {...register(`experiences.${index}.jobTitle`)}
              />
              <TextField
                label={t('seekerProfile.form.employerName')}
                optional={t('common.optional')}
                error={fieldError(jobErrors?.employerName)}
                {...register(`experiences.${index}.employerName`)}
              />
              <TextField
                label={t('seekerProfile.form.place')}
                optional={t('common.optional')}
                error={fieldError(jobErrors?.place)}
                {...register(`experiences.${index}.place`)}
              />
              <div className="grid grid-cols-2 gap-3">
                <TextField
                  label={`${t('seekerProfile.form.startMonth')} *`}
                  type="month"
                  max={latest}
                  placeholder="2020-01"
                  error={fieldError(jobErrors?.startMonth)}
                  {...register(`experiences.${index}.startMonth`)}
                />
                {!isCurrent && (
                  <TextField
                    label={`${t('seekerProfile.form.endMonth')} *`}
                    type="month"
                    max={latest}
                    placeholder="2024-12"
                    error={fieldError(jobErrors?.endMonth)}
                    {...register(`experiences.${index}.endMonth`)}
                  />
                )}
              </div>
            </div>
            <label className="mt-3 flex min-h-11 items-center gap-3 text-sm font-medium text-ink">
              <input type="checkbox" className="size-5 accent-brand" {...register(`experiences.${index}.current`)} />
              {t('seekerProfile.form.currentJob')}
            </label>
            <TextAreaField
              className="mt-2"
              label={t('seekerProfile.form.description')}
              optional={t('common.optional')}
              rows={2}
              maxLength={500}
              error={fieldError(jobErrors?.description)}
              {...register(`experiences.${index}.description`)}
            />
            <Button variant="ghost" className="mt-2 -ml-2 px-2 text-danger hover:bg-danger-soft" onClick={() => remove(index)}>
              <Trash2 aria-hidden className="size-4" />
              {t('seekerProfile.form.removeJob')}
            </Button>
          </fieldset>
        );
      })}
      <Button variant="secondary" disabled={fields.length >= MAX_EXPERIENCES} onClick={() => prepend({ ...emptyExperience })}>
        <Plus aria-hidden className="size-4" />
        {t('seekerProfile.form.addJob')}
      </Button>
    </div>
  );
}
