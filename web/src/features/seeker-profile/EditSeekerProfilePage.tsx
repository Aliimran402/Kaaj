import { zodResolver } from '@hookform/resolvers/zod';
import { ArrowLeft, Lock, MapPin, Mic, Save, ShieldCheck, X } from 'lucide-react';
import { useEffect, useId, useState, type ComponentProps, type ReactNode } from 'react';
import { useForm, useWatch, type FieldError } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router';
import { MapPicker } from '../../components/MapPicker';
import {
  Alert,
  Button,
  ButtonLink,
  Card,
  Container,
  ErrorAlert,
  PageBanner,
  SelectField,
  Spinner,
  TextField,
} from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { showServerFieldErrors, useFieldErrorText } from '../auth/formErrors';
import { useOccupationName, useOccupations, useSaveSeekerProfile, useSeekerProfile, useSkillSuggestions } from './api';
import { applyVoice } from '../voice-profile/merge';
import type { VoiceChoice } from '../voice-profile/types';
import { PhotoCard } from './PhotoCard';
import { PROFILE_FIELDS, profileSchema, toFormValues, toInput } from './schema';
import { SkillsField } from './SkillsField';
import {
  AREAS,
  EDUCATION_LEVELS,
  JOB_TYPES,
  LANGUAGES,
  MAX_EXPERIENCE_YEARS,
  MAX_OTHER_OCCUPATIONS,
  SHIFTS,
  WAGE_PERIODS,
  type SeekerProfile,
} from './types';
import { WorkHistoryFields } from './WorkHistoryFields';

/** View: create or edit the job seeker's profile, as in the Figma "Edit profile" screen. */
export function EditSeekerProfilePage() {
  const { t } = useTranslation();
  const profile = useSeekerProfile();
  // The occupation list too: a <select> can only show the saved occupation once its <option> exists.
  const occupationList = useOccupations();
  const creating = profile.isSuccess && profile.data === null;
  const title = creating ? t('seekerProfile.createTitle') : t('seekerProfile.editTitle');
  usePageTitle(title);

  return (
    <>
      <PageBanner title={title} subtitle={creating ? t('seekerProfile.createSubtitle') : t('seekerProfile.editSubtitle')}>
        <div className="mt-3 flex flex-wrap gap-x-6">
          {profile.data && (
            <Link
              to="/seeker/profile"
              className="focus-ring inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand hover:text-brand-hover"
            >
              <ArrowLeft aria-hidden className="size-4" />
              {t('seekerProfile.backToProfile')}
            </Link>
          )}
          <Link
            to="/seeker/profile/voice"
            className="focus-ring inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand hover:text-brand-hover"
          >
            <Mic aria-hidden className="size-4" />
            {t('voiceProfile.entry.byVoice')}
          </Link>
        </div>
      </PageBanner>
      {profile.isPending || occupationList.isPending ? (
        <Spinner />
      ) : profile.isError ? (
        <Container className="py-8">
          <ErrorAlert error={profile.error} />
        </Container>
      ) : (
        <ProfileForm profile={profile.data} />
      )}
    </>
  );
}

/** Rendered once the saved profile (or null) has arrived, so the form starts with the saved values. */
function ProfileForm({ profile }: { profile: SeekerProfile | null }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const english = language === 'en';
  const navigate = useNavigate();
  const { hash, state } = useLocation();
  // Suggestions the job seeker kept from a voice note (M3-3): in the form for a last check, saved only with Save
  const voice = (state as { voice?: VoiceChoice } | null)?.voice;
  const save = useSaveSeekerProfile();
  const occupations = useOccupations();
  const skillSuggestions = useSkillSuggestions();
  const occupationName = useOccupationName();
  const fieldError = useFieldErrorText();
  const areasId = useId();
  const {
    register,
    control,
    handleSubmit,
    setError,
    setValue,
    formState: { errors, isSubmitted },
  } = useForm({
    resolver: zodResolver(profileSchema),
    defaultValues: voice ? applyVoice(toFormValues(profile), voice) : toFormValues(profile),
  });
  const [fullName, primary, others, skills, latitude, longitude] = useWatch({
    control,
    name: ['fullName', 'primaryOccupation', 'otherOccupations', 'skills', 'homeLatitude', 'homeLongitude'],
  });
  const [showMap, setShowMap] = useState(latitude != null);

  // "/seeker/profile/edit#education" (from the completeness meter) opens at that section.
  useEffect(() => {
    if (!hash) return;
    document.getElementById(decodeURIComponent(hash.slice(1)))?.scrollIntoView({ block: 'start' });
  }, [hash]);

  const onSubmit = handleSubmit((values) => {
    if (save.isPending) return;
    save.mutate(toInput(values), {
      onSuccess: () => void navigate('/seeker/profile', { state: { saved: true } }),
      onError: (error) => showServerFieldErrors(error, setError, PROFILE_FIELDS),
    });
  });

  const chosen = [primary, ...others];
  const suggestions = (skillSuggestions.data ?? [])
    .filter((skill) => skill.occupations.some((code) => chosen.includes(code)))
    .map((skill) => (english ? skill.en : skill.bn));
  const otherChoices = (occupations.data ?? []).filter((item) => !chosen.includes(item.code));
  const hasErrors = Object.keys(errors).length > 0;

  return (
    <form onSubmit={onSubmit} noValidate>
      <datalist id={areasId}>
        {AREAS.map((area) => (
          <option key={area.en} value={english ? area.en : area.bn}>
            {english ? area.en : area.bn}
          </option>
        ))}
      </datalist>
      {voice && (
        <Container className="pt-8">
          <Alert tone="success">
            <p>{t('voiceProfile.filled')}</p>
          </Alert>
        </Container>
      )}

      {/* On phones one column, with the photo and completeness first (see SeekerProfilePage for the trick). */}
      <Container className="flex flex-col gap-6 py-8 sm:py-10 lg:grid lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start">
        <div className="max-lg:contents lg:space-y-6">
          <Section id="basic" title={t('seekerProfile.form.basicTitle')} aside={t('seekerProfile.form.requiredNote')}>
            <div className="grid gap-4 md:grid-cols-2">
              <TextField
                label={`${t('seekerProfile.form.fullName')} *`}
                placeholder={t('seekerProfile.form.fullNamePlaceholder')}
                autoComplete="name"
                error={fieldError(errors.fullName)}
                {...register('fullName')}
              />
              <TextField
                label={`${t('seekerProfile.form.phone')} *`}
                type="tel"
                inputMode="tel"
                autoComplete="tel"
                placeholder="01712-345678"
                hint={t('seekerProfile.form.phoneHint')}
                error={fieldError(errors.phone)}
                {...register('phone')}
              />
              <TextField
                label={`${t('seekerProfile.form.homeArea')} *`}
                placeholder={t('seekerProfile.form.homeAreaPlaceholder')}
                list={areasId}
                autoComplete="address-level2"
                error={fieldError(errors.homeArea)}
                {...register('homeArea')}
              />
              <fieldset>
                <legend className="mb-1.5 text-sm font-semibold text-ink">{t('seekerProfile.form.languages')}</legend>
                <div className="flex flex-wrap gap-2">
                  {LANGUAGES.map((code) => (
                    <ChipCheckbox key={code} value={code} {...register('languages')}>
                      {t(`seekerProfile.languages.${code}`)}
                    </ChipCheckbox>
                  ))}
                </div>
              </fieldset>
            </div>
            <div className="mt-4">
              {showMap ? (
                <div className="space-y-2">
                  <p className="text-sm font-semibold text-ink">
                    {t('seekerProfile.form.pinHome')}
                    <span className="ml-1.5 font-normal text-muted">({t('common.optional')})</span>
                  </p>
                  <MapPicker
                    value={latitude != null && longitude != null ? { lat: latitude, lng: longitude } : null}
                    onChange={(point) => {
                      setValue('homeLatitude', point?.lat ?? null, { shouldDirty: true });
                      setValue('homeLongitude', point?.lng ?? null, { shouldDirty: true });
                    }}
                  />
                </div>
              ) : (
                <Button variant="ghost" className="-ml-2 px-2" onClick={() => setShowMap(true)}>
                  <MapPin aria-hidden className="size-4" />
                  {t('seekerProfile.form.pinHome')}
                </Button>
              )}
              {!showMap && <p className="text-sm text-muted">{t('seekerProfile.form.pinHint')}</p>}
            </div>
          </Section>

          <Section id="work" title={t('seekerProfile.form.workTitle')}>
            {occupations.isError && <ErrorAlert error={occupations.error} />}
            <div className="grid gap-4 md:grid-cols-2">
              <SelectField
                label={`${t('seekerProfile.form.primaryOccupation')} *`}
                error={fieldError(errors.primaryOccupation)}
                disabled={!occupations.data}
                {...register('primaryOccupation', {
                  onChange: (event: { target: { value: string } }) =>
                    setValue(
                      'otherOccupations',
                      others.filter((code) => code !== event.target.value),
                    ),
                })}
              >
                <option value="">{occupations.data ? t('seekerProfile.form.choose') : t('common.loading')}</option>
                {(occupations.data ?? []).map((item) => (
                  <option key={item.code} value={item.code}>
                    {english ? item.en : item.bn}
                  </option>
                ))}
              </SelectField>
              <SelectField label={t('seekerProfile.form.experienceYears')} {...register('experienceYears')}>
                <option value="">{t('seekerProfile.form.choose')}</option>
                <option value="0">{t('seekerProfile.form.lessThanAYear')}</option>
                {Array.from({ length: MAX_EXPERIENCE_YEARS }, (_, i) => i + 1).map((years) => (
                  <option key={years} value={String(years)}>
                    {t('seekerProfile.form.years', { count: years, years: formatNumber(years, language) })}
                  </option>
                ))}
              </SelectField>
            </div>

            <div className="mt-5">
              <p className="mb-1.5 text-sm font-semibold text-ink">
                {t('seekerProfile.form.otherOccupations')}
                <span className="ml-1.5 font-normal text-muted">({t('common.optional')})</span>
              </p>
              {others.length > 0 && (
                <ul className="mb-3 flex flex-wrap gap-2">
                  {others.map((code) => (
                    <li
                      key={code}
                      className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-line bg-page py-0.5 pr-1 pl-3 text-sm text-ink"
                    >
                      {occupationName(code)}
                      <button
                        type="button"
                        onClick={() => setValue('otherOccupations', others.filter((other) => other !== code), { shouldDirty: true })}
                        aria-label={t('seekerProfile.form.removeItem', { name: occupationName(code) })}
                        className="focus-ring grid size-8 place-items-center rounded-md text-muted hover:bg-white hover:text-danger"
                      >
                        <X aria-hidden className="size-4" />
                      </button>
                    </li>
                  ))}
                </ul>
              )}
              <SelectField
                label={t('seekerProfile.form.addOccupation')}
                className="sm:max-w-sm"
                value=""
                disabled={!occupations.data || others.length >= MAX_OTHER_OCCUPATIONS}
                hint={t('seekerProfile.form.otherHint', { max: formatNumber(MAX_OTHER_OCCUPATIONS, language) })}
                onChange={(event) => {
                  const code = event.target.value;
                  if (code) setValue('otherOccupations', [...others, code], { shouldDirty: true });
                }}
              >
                <option value="">{t('seekerProfile.form.choose')}</option>
                {otherChoices.map((item) => (
                  <option key={item.code} value={item.code}>
                    {english ? item.en : item.bn}
                  </option>
                ))}
              </SelectField>
            </div>

            <div className="mt-5">
              <SkillsField
                value={skills}
                onChange={(next) => setValue('skills', next, { shouldDirty: true, shouldValidate: isSubmitted })}
                suggestions={suggestions}
                error={fieldError(errors.skills as FieldError | undefined)}
              />
            </div>
          </Section>

          <div className="grid gap-6 md:grid-cols-2">
            <Section id="education" title={t('seekerProfile.form.educationTitle')} gain={gainOf(profile, 'education')}>
              <div className="space-y-4">
                <SelectField label={t('seekerProfile.form.educationLevel')} {...register('educationLevel')}>
                  <option value="">{t('seekerProfile.form.selectEducation')}</option>
                  {EDUCATION_LEVELS.map((level) => (
                    <option key={level} value={level}>
                      {t(`seekerProfile.educationLevels.${level}`)}
                    </option>
                  ))}
                </SelectField>
                <TextField
                  label={t('seekerProfile.form.institution')}
                  optional={t('common.optional')}
                  placeholder={t('seekerProfile.form.institutionPlaceholder')}
                  error={fieldError(errors.institution)}
                  {...register('institution')}
                />
              </div>
            </Section>

            <Section id="shifts" title={t('seekerProfile.form.shiftsTitle')} gain={gainOf(profile, 'shifts')}>
              <fieldset>
                <legend className="text-sm text-muted">{t('seekerProfile.form.shiftsHint')}</legend>
                <div className="mt-3 space-y-1">
                  {SHIFTS.map((shift) => (
                    <label key={shift} className="flex min-h-11 items-center gap-3 rounded-lg px-1 text-sm text-ink hover:bg-page">
                      <input type="checkbox" value={shift} className="size-5 accent-brand" {...register('shifts')} />
                      <span className="flex-1 font-medium">{t(`seekerProfile.shiftNames.${shift}`)}</span>
                      <span className="text-xs text-muted">{t(`seekerProfile.shiftTimes.${shift}`)}</span>
                    </label>
                  ))}
                </div>
              </fieldset>
            </Section>
          </div>

          <Section id="history" title={t('seekerProfile.form.historyTitle')} aside={t('seekerProfile.form.historyHint')}>
            <WorkHistoryFields control={control} register={register} errors={errors} />
          </Section>
        </div>

        <div className="max-lg:contents lg:space-y-6">
          <div className="max-lg:order-first">
            <PhotoCard profile={profile} name={fullName} />
          </div>

          <Section id="preferences" title={t('seekerProfile.form.preferencesTitle')}>
            <div className="space-y-4">
              <fieldset>
                <legend className="mb-1.5 text-sm font-semibold text-ink">{t('seekerProfile.form.expectedWage')}</legend>
                <div className="grid grid-cols-2 gap-3">
                  <TextField
                    label={t('seekerProfile.form.wageMin')}
                    inputMode="numeric"
                    placeholder={formatNumber(22000, language, { useGrouping: false })}
                    error={fieldError(errors.wageMin)}
                    {...register('wageMin')}
                  />
                  <TextField
                    label={t('seekerProfile.form.wageMax')}
                    inputMode="numeric"
                    placeholder={formatNumber(28000, language, { useGrouping: false })}
                    error={fieldError(errors.wageMax)}
                    {...register('wageMax')}
                  />
                </div>
                <SelectField label={t('seekerProfile.form.wagePeriod')} className="mt-3" {...register('wagePeriod')}>
                  {WAGE_PERIODS.map((period) => (
                    <option key={period} value={period}>
                      {t(`seekerProfile.wage.periods.${period}`)}
                    </option>
                  ))}
                </SelectField>
              </fieldset>
              <SelectField label={t('seekerProfile.form.jobType')} {...register('jobType')}>
                <option value="">{t('seekerProfile.form.choose')}</option>
                {JOB_TYPES.map((type) => (
                  <option key={type} value={type}>
                    {t(`seekerProfile.jobTypes.${type}`)}
                  </option>
                ))}
              </SelectField>
              <TextField
                label={t('seekerProfile.form.preferredArea')}
                placeholder={t('seekerProfile.form.preferredAreaPlaceholder')}
                list={areasId}
                error={fieldError(errors.preferredArea)}
                {...register('preferredArea')}
              />
              <label className="flex min-h-11 items-start gap-3 text-sm text-ink">
                <input type="checkbox" className="mt-0.5 size-5 shrink-0 accent-brand" {...register('openToWork')} />
                <span>
                  <span className="block font-semibold">{t('seekerProfile.form.openToWork')}</span>
                  <span className="block text-muted">{t('seekerProfile.form.openToWorkHint')}</span>
                </span>
              </label>
              <p className="flex items-start gap-2 rounded-lg bg-brand-soft p-3 text-sm text-ink">
                <ShieldCheck aria-hidden className="mt-0.5 size-4 shrink-0 text-brand" />
                {t('seekerProfile.form.preferencesNote')}
              </p>
            </div>
          </Section>

          <div className="rounded-2xl border border-brand/15 bg-brand-soft p-5">
            <p className="flex items-center gap-2 font-bold text-ink">
              <ShieldCheck aria-hidden className="size-5 text-brand" />
              {t('seekerProfile.privacy.title')}
            </p>
            <p className="mt-2 text-sm text-ink">{t('seekerProfile.privacy.text')}</p>
          </div>
        </div>
      </Container>

      {/* The Save bar stays at the bottom of the screen while the long form scrolls. */}
      <div className="sticky bottom-0 z-10 border-t border-line bg-white/95 backdrop-blur">
        <Container className="space-y-3 py-3">
          {isSubmitted && hasErrors && <Alert tone="error">{t('errors.validation')}</Alert>}
          <ErrorAlert error={save.error} />
          <div className="flex flex-wrap items-center gap-3">
            <p className="hidden min-w-0 flex-1 items-start gap-2 text-sm sm:flex">
              <Lock aria-hidden className="mt-0.5 size-4 shrink-0 text-muted" />
              <span>
                <span className="block font-semibold text-ink">{t('seekerProfile.form.controlTitle')}</span>
                <span className="block text-muted">{t('seekerProfile.form.controlText')}</span>
              </span>
            </p>
            <div className="flex w-full gap-3 sm:w-auto">
              <ButtonLink to={profile ? '/seeker/profile' : '/'} variant="secondary" size="lg" className="flex-1 sm:flex-none">
                {t('seekerProfile.form.cancel')}
              </ButtonLink>
              <Button type="submit" size="lg" className="flex-1 sm:flex-none" loading={save.isPending}>
                {!save.isPending && <Save aria-hidden className="hidden size-5 sm:block" />}
                {save.isPending
                  ? t('seekerProfile.form.saving')
                  : profile
                    ? t('seekerProfile.form.save')
                    : t('seekerProfile.form.create')}
              </Button>
            </div>
          </div>
        </Container>
      </div>
    </form>
  );
}

/** "+10%" on a section whose part of the profile is still empty, as in the Figma design. */
function gainOf(profile: SeekerProfile | null, field: 'education' | 'shifts'): number | undefined {
  return profile?.missing.find((item) => item.field === field)?.points;
}

function Section({
  id,
  title,
  aside,
  gain,
  children,
}: {
  id: string;
  title: string;
  aside?: string;
  gain?: number;
  children: ReactNode;
}) {
  const { t, i18n } = useTranslation();
  const headingId = `${id}-title`;
  return (
    <section id={id} aria-labelledby={headingId} className="scroll-mt-6">
      <Card>
        <div className="mb-4 flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
          <h2 id={headingId} className="text-lg font-bold text-ink">
            {title}
          </h2>
          {gain ? (
            <span className="rounded-full bg-warning-soft px-2.5 py-0.5 text-xs font-semibold text-warning">
              {t('seekerProfile.strength.points', { points: formatNumber(gain, i18n.resolvedLanguage ?? 'bn') })}
            </span>
          ) : (
            aside && <span className="text-xs text-muted">{aside}</span>
          )}
        </div>
        {children}
      </Card>
    </section>
  );
}

/** A checkbox that looks like a chip (languages). */
function ChipCheckbox({ children, ...input }: ComponentProps<'input'> & { children: ReactNode }) {
  return (
    <label className="relative inline-flex min-h-11 cursor-pointer items-center">
      <input type="checkbox" className="peer sr-only" {...input} />
      <span className="rounded-lg border border-line-strong bg-white px-3 py-2 text-sm font-medium text-ink peer-checked:border-brand peer-checked:bg-brand-soft peer-checked:text-brand peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-brand">
        {children}
      </span>
    </label>
  );
}
