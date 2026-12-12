import { zodResolver } from '@hookform/resolvers/zod';
import { ArrowLeft, ArrowRight, Check, Save, Send } from 'lucide-react';
import { useId, useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useLocation, useNavigate, useParams } from 'react-router';
import { MapPicker } from '../../components/MapPicker';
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
  TextLink,
} from '../../components/ui';
import { ApiError } from '../../lib/api';
import { formatDay } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { showServerFieldErrors, useFieldErrorText } from '../auth/formErrors';
import { LICENCE_CLASSES } from '../documents/types';
import { useEmployerProfile } from '../employer-profile/api';
import type { EmployerProfile } from '../employer-profile/types';
import { useOccupationName, useOccupations, useSkillSuggestions } from '../seeker-profile/api';
import { AREAS, JOB_TYPES, SHIFTS, WAGE_PERIODS } from '../seeker-profile/types';
import { AssistantPanel } from './AssistantPanel';
import { useCreateJob, useJob, useUpdateJob } from './api';
import { deadlineProblem, deadlineRange } from './deadline';
import { draftValues } from './draft';
import { noticeFor, type Notice } from './notices';
import { JobSkillsField } from './JobSkillsField';
import { JobCard } from './parts';
import {
  JOB_FIELDS,
  STEP_FIELDS,
  firstStepWithError,
  jobSchema,
  publishProblems,
  stepOf,
  stepOfCode,
  toFormValues,
  toInput,
  type JobField,
  type JobFormValues,
} from './schema';
import { EXPIRY_DAYS, type Job, type JobContent, type JobDraft } from './types';

const STEPS = ['details', 'wage', 'place', 'requirements'] as const;
const LAST_STEP = STEPS.length - 1;

/** View: "Post a job" (/employer/jobs/new) and "Edit job post" (/employer/jobs/:id/edit), in four short steps. */
export function JobFormPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const editing = Boolean(id);
  const title = t(editing ? 'employerJobs.form.editTitle' : 'employerJobs.form.newTitle');
  usePageTitle(title);
  const profile = useEmployerProfile();
  const job = useJob(id);
  const loading = profile.isPending || (editing && job.isPending);
  const error = profile.error ?? job.error;

  return (
    <>
      <PageBanner title={title} subtitle={t('employerJobs.form.subtitle', { days: EXPIRY_DAYS })} />
      {loading ? (
        <Spinner />
      ) : error ? (
        <Container className="space-y-4 py-8">
          <ErrorAlert error={error} />
          <TextLink to="/employer/jobs">{t('employerJobs.backToList')}</TextLink>
        </Container>
      ) : (
        <JobForm key={job.data?.id ?? 'new'} job={job.data ?? null} profile={profile.data ?? null} />
      )}
    </>
  );
}

function JobForm({ job, profile }: { job: Job | null; profile: EmployerProfile | null }) {
  const { t, i18n } = useTranslation();
  const english = i18n.resolvedLanguage === 'en';
  const navigate = useNavigate();
  const location = useLocation();
  const fieldError = useFieldErrorText();
  const occupations = useOccupations();
  const occupationName = useOccupationName();
  const skillSuggestions = useSkillSuggestions();
  const create = useCreateJob();
  const update = useUpdateJob();
  // One key for this form: a retried "Publish" (double tap, lost answer) never makes a second post.
  const [idempotencyKey] = useState(() => crypto.randomUUID());
  const [step, setStep] = useState(0);
  const [openedAt] = useState(() => new Date()); // for the closing date box's first and last day
  const areaListId = useId();
  const [drafted, setDrafted] = useState(false); // the assistant's draft is in the form
  const {
    register,
    control,
    getValues,
    handleSubmit,
    reset,
    setError,
    setValue,
    trigger,
    formState: { errors },
  } = useForm<JobFormValues>({ resolver: zodResolver(jobSchema), defaultValues: toFormValues(job, profile) });
  const values = useWatch({ control }) as JobFormValues;

  const live = job?.status === 'PUBLISHED' || job?.status === 'PAUSED';
  const editable = !job || job.allowedActions.includes('EDIT');
  const saving = create.isPending || update.isPending;
  const saveError = create.error ?? update.error;
  const reposted = (location.state as { notice?: Notice } | null)?.notice === 'reposted';

  if (!editable) {
    return (
      <Container className="space-y-4 py-8">
        <Alert tone="warning">
          <p>{t('employerJobs.form.notEditable')}</p>
        </Alert>
        <TextLink to={`/employer/jobs/${job?.id}`}>{t('employerJobs.backToPost')}</TextLink>
      </Container>
    );
  }

  function goTo(next: number) {
    setStep(next);
    window.scrollTo({ top: 0 });
  }

  /** "Use this draft" (the M3-5 assistant): what the draft has replaces those fields; the rest of the form stays. */
  function applyDraft(draft: JobDraft) {
    const codes = (occupations.data ?? []).map((occupation) => occupation.code);
    reset({ ...getValues(), ...draftValues(draft, english, codes) }, { keepDefaultValues: true });
    setDrafted(true);
    goTo(0);
  }

  async function next() {
    if (await trigger([...STEP_FIELDS[step]])) goTo(step + 1);
  }

  /** Saves the post; publish: true also publishes a draft. A live post must stay complete. */
  function save(publish: boolean) {
    void handleSubmit(
      (form) => {
        if (saving) return;
        const problems: [JobField, string][] = publish || live ? publishProblems(form) : [];
        // Like the server: a new or changed date, and the date of a post that goes or stays live, must be possible
        if (publish || live || form.deadline !== (job?.deadline ?? '')) {
          const deadline = deadlineProblem(form.deadline, job, new Date());
          if (deadline) problems.push(['deadline', deadline]);
        }
        if (problems.length > 0) {
          for (const [field, message] of problems) setError(field, { type: 'publish', message });
          goTo(Math.min(...problems.map(([field]) => stepOf(field))));
          return;
        }
        const options = {
          onSuccess: (saved: Job) =>
            void navigate(`/employer/jobs/${saved.id}`, { state: { notice: noticeFor(saved, publish) } }),
          onError: (error: Error) => {
            showServerFieldErrors(error, setError, JOB_FIELDS);
            if (!(error instanceof ApiError)) return;
            const fields = Object.keys(error.fieldErrors);
            const errorStep = fields.length > 0 ? Math.min(...fields.map(stepOf)) : stepOfCode(error.code);
            if (errorStep != null && errorStep !== step) goTo(errorStep);
          },
        };
        const input = toInput(form);
        if (job) update.mutate({ id: job.id, input, submit: publish && job.status === 'DRAFT' }, options);
        else create.mutate({ input, submit: publish, idempotencyKey }, options);
      },
      (invalid) => goTo(firstStepWithError(invalid)),
    )();
  }

  const deadlineDays = deadlineRange(job, openedAt);
  const suggestions = (skillSuggestions.data ?? [])
    .filter((skill) => values.occupation && skill.occupations.includes(values.occupation))
    .map((skill) => (english ? skill.en : skill.bn));

  return (
    <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start">
      <div className="space-y-4">
        {!profile && (
          <Alert tone="warning">
            <p>{t('employerJobs.form.noProfile')}</p>
            <TextLink to="/employer/profile">{t('employerJobs.form.openProfile')}</TextLink>
          </Alert>
        )}
        {profile && !profile.verified && (
          <Alert tone="info">
            <p>{t('employerJobs.form.unverified')}</p>
            <TextLink to="/employer/profile">{t('employerJobs.form.openProfile')}</TextLink>
          </Alert>
        )}
        {reposted && (
          <Alert tone="success">
            <p>{t('employerJobs.notices.reposted')}</p>
          </Alert>
        )}
        {!job && <AssistantPanel onUse={applyDraft} />}
        {drafted && (
          <Alert tone="success">
            <p>{t('assistant.used')}</p>
          </Alert>
        )}

        <Card>
          <Stepper step={step} onStep={goTo} />

          <form
            onSubmit={(event) => {
              event.preventDefault();
              if (step < LAST_STEP) void next();
              else save(!live);
            }}
            noValidate
            className="mt-6 space-y-5"
          >
            <h2 className="text-lg font-bold text-ink">{t(`employerJobs.steps.${STEPS[step]}`)}</h2>

            {step === 0 && (
              <>
                <div className="grid gap-4 md:grid-cols-2">
                  <TextField
                    label={t('employerJobs.form.titleBn')}
                    placeholder={t('employerJobs.form.titlePlaceholder')}
                    error={fieldError(errors.titleBn)}
                    {...register('titleBn')}
                  />
                  <TextField
                    label={t('employerJobs.form.titleEn')}
                    optional={t('common.optional')}
                    placeholder="Pickup driver"
                    hint={t('employerJobs.form.otherLanguageHint')}
                    error={fieldError(errors.titleEn)}
                    {...register('titleEn')}
                  />
                  <SelectField
                    label={t('employerJobs.form.category')}
                    error={fieldError(errors.occupation)}
                    {...register('occupation')}
                  >
                    <option value="">{t('employerJobs.form.chooseCategory')}</option>
                    {(occupations.data ?? []).map((occupation) => (
                      <option key={occupation.code} value={occupation.code}>
                        {english ? occupation.en : occupation.bn}
                      </option>
                    ))}
                  </SelectField>
                  <SelectField label={t('employerJobs.form.jobType')} {...register('jobType')}>
                    {JOB_TYPES.map((type) => (
                      <option key={type} value={type}>
                        {t(`seekerProfile.jobTypes.${type}`)}
                      </option>
                    ))}
                  </SelectField>
                  <TextField
                    label={t('employerJobs.form.openings')}
                    inputMode="numeric"
                    hint={t('employerJobs.form.openingsHint')}
                    error={fieldError(errors.openings)}
                    {...register('openings')}
                  />
                  <div>
                    <TextField
                      label={t('employerJobs.form.deadline')}
                      optional={t('common.optional')}
                      type="date"
                      min={deadlineDays.min}
                      max={deadlineDays.max}
                      hint={t('employerJobs.form.deadlineHint', { days: EXPIRY_DAYS })}
                      error={fieldError(errors.deadline)}
                      {...register('deadline')}
                    />
                    {values.deadline && (
                      <Button
                        variant="ghost"
                        className="mt-1 -ml-4"
                        onClick={() => setValue('deadline', '', { shouldDirty: true, shouldValidate: true })}
                      >
                        {t('employerJobs.deadline.remove')}
                      </Button>
                    )}
                  </div>
                </div>
                <TextAreaField
                  label={t('employerJobs.form.descriptionBn')}
                  rows={5}
                  placeholder={t('employerJobs.form.descriptionPlaceholder')}
                  error={fieldError(errors.descriptionBn)}
                  {...register('descriptionBn')}
                />
                <TextAreaField
                  label={t('employerJobs.form.descriptionEn')}
                  optional={t('common.optional')}
                  rows={4}
                  hint={t('employerJobs.form.otherLanguageHint')}
                  error={fieldError(errors.descriptionEn)}
                  {...register('descriptionEn')}
                />
              </>
            )}

            {step === 1 && (
              <>
                <Alert tone="info">
                  <p>{t('employerJobs.form.wageInfo')}</p>
                </Alert>
                <div className="grid gap-4 md:grid-cols-3">
                  <TextField
                    label={t('employerJobs.form.wageMin')}
                    inputMode="numeric"
                    placeholder="15000"
                    error={fieldError(errors.wageMin)}
                    {...register('wageMin')}
                  />
                  <TextField
                    label={t('employerJobs.form.wageMax')}
                    inputMode="numeric"
                    placeholder="20000"
                    hint={t('employerJobs.form.wageMaxHint')}
                    error={fieldError(errors.wageMax)}
                    {...register('wageMax')}
                  />
                  <SelectField label={t('employerJobs.form.wagePeriod')} {...register('wagePeriod')}>
                    {WAGE_PERIODS.map((period) => (
                      <option key={period} value={period}>
                        {t(`seekerProfile.wage.periods.${period}`)}
                      </option>
                    ))}
                  </SelectField>
                  <SelectField label={t('employerJobs.form.shift')} {...register('shift')}>
                    {SHIFTS.map((shift) => (
                      <option key={shift} value={shift}>
                        {t(`seekerProfile.shiftNames.${shift}`)}
                      </option>
                    ))}
                  </SelectField>
                  <TextField
                    label={t('employerJobs.form.startTime')}
                    type="time"
                    error={fieldError(errors.startTime)}
                    {...register('startTime')}
                  />
                  <TextField
                    label={t('employerJobs.form.endTime')}
                    type="time"
                    hint={t('employerJobs.form.hoursHint')}
                    error={fieldError(errors.endTime)}
                    {...register('endTime')}
                  />
                </div>
              </>
            )}

            {step === 2 && (
              <>
                <label className="flex min-h-12 cursor-pointer items-center gap-3 rounded-lg border border-line px-3.5">
                  <input type="checkbox" className="size-5 accent-brand" {...register('remote')} />
                  <span className="text-sm font-semibold text-ink">{t('employerJobs.form.remote')}</span>
                </label>
                {values.remote ? (
                  <Alert tone="info">
                    <p>{t('employerJobs.form.remoteInfo')}</p>
                  </Alert>
                ) : (
                  <>
                    <TextField
                      label={t('employerJobs.form.area')}
                      placeholder={t('employerJobs.form.areaPlaceholder')}
                      hint={t('employerJobs.form.areaHint')}
                      list={areaListId}
                      error={fieldError(errors.areaName)}
                      {...register('areaName')}
                    />
                    <datalist id={areaListId}>
                      {AREAS.map((area) => (
                        <option key={area.en} value={english ? area.en : area.bn}>
                          {english ? area.en : area.bn}
                        </option>
                      ))}
                    </datalist>
                    <div>
                      <p className="mb-1.5 text-sm font-semibold text-ink">{t('employerJobs.form.pin')}</p>
                      <MapPicker
                        value={
                          values.latitude != null && values.longitude != null
                            ? { lat: values.latitude, lng: values.longitude }
                            : null
                        }
                        onChange={(point) => {
                          setValue('latitude', point?.lat ?? null, { shouldDirty: true });
                          setValue('longitude', point?.lng ?? null, { shouldDirty: true });
                        }}
                      />
                      {errors.latitude && <FieldMessage>{fieldError(errors.latitude)}</FieldMessage>}
                    </div>
                  </>
                )}
              </>
            )}

            {step === 3 && (
              <>
                <TextField
                  label={t('employerJobs.form.experience')}
                  optional={t('common.optional')}
                  inputMode="numeric"
                  className="sm:max-w-xs"
                  hint={t('employerJobs.form.experienceHint')}
                  error={fieldError(errors.minExperienceYears)}
                  {...register('minExperienceYears')}
                />
                <JobSkillsField
                  value={values.skills}
                  onChange={(skills) => setValue('skills', skills, { shouldDirty: true, shouldValidate: true })}
                  suggestions={suggestions}
                  error={fieldError(errors.skills as Parameters<typeof fieldError>[0])}
                />
                <fieldset className="space-y-3">
                  <legend className="mb-1.5 text-sm font-semibold text-ink">{t('employerJobs.form.documents')}</legend>
                  <SelectField
                    label={t('employerJobs.form.licence')}
                    className="sm:max-w-sm"
                    {...register('licenceClass')}
                  >
                    <option value="">{t('employerJobs.form.noLicence')}</option>
                    {LICENCE_CLASSES.map((licenceClass) => (
                      <option key={licenceClass} value={licenceClass}>
                        {t(`credential.classes.${licenceClass}`)}
                      </option>
                    ))}
                  </SelectField>
                  {values.licenceClass && (
                    <label className="flex min-h-11 cursor-pointer items-center gap-3">
                      <input type="checkbox" className="size-5 accent-brand" {...register('professionalLicence')} />
                      <span className="text-sm text-ink">{t('employerJobs.form.professionalLicence')}</span>
                    </label>
                  )}
                  {values.occupation && (
                    <label className="flex min-h-11 cursor-pointer items-center gap-3">
                      <input type="checkbox" className="size-5 accent-brand" {...register('certificate')} />
                      <span className="text-sm text-ink">
                        {t('employerJobs.form.certificate', { trade: occupationName(values.occupation) })}
                      </span>
                    </label>
                  )}
                  <p className="text-sm text-muted">{t('employerJobs.form.documentsHint')}</p>
                </fieldset>
              </>
            )}

            <ErrorAlert error={saveError} />

            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-line pt-5">
              {step > 0 ? (
                <Button variant="ghost" onClick={() => goTo(step - 1)}>
                  <ArrowLeft aria-hidden className="size-4" />
                  {t('employerJobs.form.back')}
                </Button>
              ) : (
                <span />
              )}
              <div className="flex flex-wrap justify-end gap-2">
                {live ? (
                  <Button
                    type={step === LAST_STEP ? 'submit' : 'button'}
                    variant={step === LAST_STEP ? 'primary' : 'secondary'}
                    loading={saving}
                    disabled={!profile}
                    onClick={step === LAST_STEP ? undefined : () => save(false)}
                  >
                    <Save aria-hidden className="size-4" />
                    {t('employerJobs.form.saveChanges')}
                  </Button>
                ) : (
                  <Button
                    variant="secondary"
                    loading={saving && !(create.variables?.submit ?? update.variables?.submit)}
                    disabled={!profile}
                    onClick={() => save(false)}
                  >
                    <Save aria-hidden className="size-4" />
                    {t('employerJobs.form.saveDraft')}
                  </Button>
                )}
                {step < LAST_STEP ? (
                  <Button type="submit">
                    {t('employerJobs.form.next')}
                    <ArrowRight aria-hidden className="size-4" />
                  </Button>
                ) : (
                  !live && (
                    <Button
                      type="submit"
                      loading={saving && Boolean(create.variables?.submit ?? update.variables?.submit)}
                      disabled={!profile}
                    >
                      <Send aria-hidden className="size-4" />
                      {t('employerJobs.form.publish')}
                    </Button>
                  )
                )}
              </div>
            </div>
          </form>
        </Card>
      </div>

      <aside className="space-y-3 lg:sticky lg:top-6" aria-labelledby="preview-title">
        <h2 id="preview-title" className="text-sm font-semibold text-muted">
          {t('employerJobs.form.preview')}
        </h2>
        <JobCard job={previewOf(values, profile)} />
        <p className="text-sm text-muted">
          {values.deadline
            ? t('employerJobs.form.previewHintDate', { date: formatDay(values.deadline, i18n.resolvedLanguage ?? 'bn') })
            : t('employerJobs.form.previewHint', { days: EXPIRY_DAYS })}
        </p>
      </aside>
    </Container>
  );
}

/** The steps as numbered buttons: any step can be opened, nothing is lost. */
function Stepper({ step, onStep }: { step: number; onStep: (step: number) => void }) {
  const { t } = useTranslation();
  return (
    <nav aria-label={t('employerJobs.form.stepsLabel')}>
      <p className="text-sm text-muted">
        {t('employerJobs.form.stepOf', { step: step + 1, total: STEPS.length })}
      </p>
      <ol className="mt-2 grid grid-cols-4 gap-1.5">
        {STEPS.map((name, index) => (
          <li key={name}>
            <button
              type="button"
              aria-current={index === step ? 'step' : undefined}
              onClick={() => onStep(index)}
              className={`focus-ring flex min-h-11 w-full flex-col items-start justify-center gap-1 rounded-lg px-1 text-left text-xs font-semibold ${
                index === step ? 'text-brand' : 'text-muted hover:text-ink'
              }`}
            >
              <span className={`h-1.5 w-full rounded-full ${index <= step ? 'bg-brand' : 'bg-line'}`} />
              <span className="flex items-center gap-1">
                {index < step && <Check aria-hidden className="size-3.5" />}
                <span className="max-sm:sr-only">{t(`employerJobs.steps.${name}`)}</span>
              </span>
            </button>
          </li>
        ))}
      </ol>
    </nav>
  );
}

const finite = (value: number | null) => (value != null && Number.isFinite(value) ? value : null);

/** The form's values as a job card, to see the post as job seekers will. */
function previewOf(values: JobFormValues, profile: EmployerProfile | null): JobContent {
  const input = toInput(values);
  return {
    id: 'preview',
    titleBn: input.titleBn ?? input.titleEn ?? '',
    titleEn: input.titleEn ?? input.titleBn ?? '',
    descriptionBn: input.descriptionBn,
    descriptionEn: input.descriptionEn,
    occupation: input.occupation,
    jobType: input.jobType,
    shift: input.shift,
    hours: input.hours,
    openings: finite(input.openings) ?? 1,
    wageMin: finite(input.wageMin),
    wageMax: finite(input.wageMax),
    wagePeriod: input.wagePeriod,
    latitude: input.latitude,
    longitude: input.longitude,
    areaName: input.areaName,
    remote: input.remote,
    minExperienceYears: finite(input.minExperienceYears),
    skills: input.skills,
    requiredDocuments: input.requiredDocuments,
    deadline: input.deadline,
    publishedAt: null,
    expiresAt: null,
    employer: profile ? { id: profile.id, name: profile.name, verified: profile.verified } : null,
  };
}
