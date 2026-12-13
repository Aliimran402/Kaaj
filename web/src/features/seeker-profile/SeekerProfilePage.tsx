import {
  BriefcaseBusiness,
  CalendarClock,
  Clock,
  GraduationCap,
  Languages,
  MapPin,
  Mic,
  Pencil,
  Phone,
  ShieldCheck,
  Star,
  UserRoundPlus,
  Wallet,
  type LucideIcon,
} from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router';
import { Alert, ButtonLink, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { formatNumber, localDigits } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { MyBadges, ProfileBadgesCard } from '../documents/VerifiedSkillBadges';
import { useOccupationName, useSeekerProfile } from './api';
import { Avatar, CompletenessRing, MissingList } from './parts';
import { useExperienceText, useMonthText, useWageText } from './profileText';
import type { SeekerProfile } from './types';

/** View: the job seeker's own profile, as in the Figma "My profile" screen. */
export function SeekerProfilePage() {
  const { t } = useTranslation();
  usePageTitle(t('seekerProfile.title'));
  const profile = useSeekerProfile();
  const location = useLocation();
  const justSaved = (location.state as { saved?: boolean } | null)?.saved === true;

  return (
    <>
      <PageBanner title={t('seekerProfile.title')} subtitle={t('seekerProfile.subtitle')} />
      {profile.isPending ? (
        <Spinner />
      ) : profile.isError ? (
        <Container className="py-8">
          <ErrorAlert error={profile.error} />
        </Container>
      ) : profile.data ? (
        <ProfileScreen profile={profile.data} justSaved={justSaved} />
      ) : (
        <NoProfileYet />
      )}
    </>
  );
}

function NoProfileYet() {
  const { t } = useTranslation();
  return (
    <Container className="py-10">
      <Card className="mx-auto max-w-xl text-center">
        <span className="mx-auto grid size-14 place-items-center rounded-full bg-brand-soft text-brand">
          <UserRoundPlus aria-hidden className="size-7" />
        </span>
        <h2 className="mt-4 text-xl font-bold text-ink">{t('seekerProfile.empty.title')}</h2>
        <p className="mt-2 text-muted">{t('seekerProfile.empty.text')}</p>
        <div className="mt-6 flex flex-col items-center gap-3">
          <ButtonLink to="/seeker/profile/edit" size="lg">
            {t('seekerProfile.empty.cta')}
          </ButtonLink>
          <ButtonLink to="/seeker/profile/voice" variant="secondary">
            <Mic aria-hidden className="size-4" />
            {t('voiceProfile.entry.byVoiceEmpty')}
          </ButtonLink>
        </div>
      </Card>
    </Container>
  );
}

function ProfileScreen({ profile, justSaved }: { profile: SeekerProfile; justSaved: boolean }) {
  const { t } = useTranslation();
  return (
    // Two columns on wide screens. On phones one column, where the columns' cards are reordered (the column divs are
    // display: contents there) so the completeness meter comes right after the name instead of at the very end.
    <Container className="flex flex-col gap-6 py-8 sm:py-10 lg:grid lg:grid-cols-[minmax(0,1fr)_22rem] lg:items-start">
      <div className="max-lg:contents lg:space-y-6">
        {justSaved && (
          <Alert tone="success" className="max-lg:order-first">
            {t('seekerProfile.saved')}
          </Alert>
        )}
        <div className="max-lg:order-first">
          <HeaderCard profile={profile} />
        </div>
        <OccupationsCard profile={profile} />
        {/* M1-1: the "Verified Skill/Licence" badges */}
        <ProfileBadgesCard />
        <SkillsCard profile={profile} />
        <ExperienceCard profile={profile} />
      </div>
      <div className="max-lg:contents lg:space-y-6">
        <div className="max-lg:-order-1">
          <StrengthCard profile={profile} />
        </div>
        <PersonalCard profile={profile} />
        <PreferencesCard profile={profile} />
        <PrivacyNote />
      </div>
    </Container>
  );
}

function HeaderCard({ profile }: { profile: SeekerProfile }) {
  const { t } = useTranslation();
  const occupationName = useOccupationName();
  const experienceText = useExperienceText();
  const headline = [
    occupationName(profile.primaryOccupation),
    profile.experienceYears == null ? null : experienceText(profile.experienceYears),
  ]
    .filter(Boolean)
    .join(' · ');
  return (
    // Not <Card>: this one has no padding around the light-blue strip at the top.
    <section className="overflow-hidden rounded-2xl border border-line bg-white shadow-[0_1px_2px_rgba(16,24,40,0.04)]">
      <div aria-hidden className="h-20 bg-brand-soft" />
      <div className="flex flex-col gap-4 px-5 pb-6 sm:flex-row sm:items-end sm:px-6">
        <div className="-mt-14 self-start">
          <Avatar photoUrl={profile.photoUrl} name={profile.fullName} />
        </div>
        <div className="min-w-0 flex-1 space-y-1">
          <h2 className="text-2xl font-bold break-words text-ink">{profile.fullName}</h2>
          <p className="font-medium text-ink">{headline}</p>
          <p className="flex items-center gap-1.5 text-sm text-muted">
            <MapPin aria-hidden className="size-4 shrink-0" />
            {profile.homeArea}
          </p>
          <p className={`flex items-center gap-1.5 text-sm font-semibold ${profile.openToWork ? 'text-success' : 'text-muted'}`}>
            <span aria-hidden className={`size-2 rounded-full ${profile.openToWork ? 'bg-success' : 'bg-muted'}`} />
            {profile.openToWork ? t('seekerProfile.header.openToWork') : t('seekerProfile.header.notOpen')}
          </p>
          <div className="pt-1">
            <MyBadges />
          </div>
        </div>
        <div className="flex w-full flex-col gap-2 sm:w-auto">
          <ButtonLink to="/seeker/profile/edit" size="lg" className="w-full sm:w-auto">
            <Pencil aria-hidden className="size-4" />
            {t('seekerProfile.edit')}
          </ButtonLink>
          <ButtonLink to="/seeker/profile/voice" variant="secondary" className="w-full sm:w-auto">
            <Mic aria-hidden className="size-4" />
            {t('voiceProfile.entry.byVoice')}
          </ButtonLink>
        </div>
      </div>
    </section>
  );
}

function SectionTitle({ children, aside }: { children: ReactNode; aside?: ReactNode }) {
  return (
    <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
      <h2 className="text-lg font-bold text-ink">{children}</h2>
      {aside && <span className="text-sm text-muted">{aside}</span>}
    </div>
  );
}

function OccupationsCard({ profile }: { profile: SeekerProfile }) {
  const { t, i18n } = useTranslation();
  const occupationName = useOccupationName();
  const count = 1 + profile.otherOccupations.length;
  return (
    <Card>
      <SectionTitle
        aside={t('seekerProfile.view.occupationCount', {
          count,
          number: formatNumber(count, i18n.resolvedLanguage ?? 'bn'),
        })}
      >
        {t('seekerProfile.view.occupations')}
      </SectionTitle>
      <ul className="mt-4 flex flex-wrap gap-2">
        <li className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-brand/30 bg-brand-soft px-3 text-sm font-semibold text-brand">
          <Star aria-hidden className="size-4" />
          {occupationName(profile.primaryOccupation)} · {t('seekerProfile.view.primary')}
        </li>
        {profile.otherOccupations.map((code) => (
          <li key={code} className="inline-flex min-h-9 items-center rounded-lg border border-line bg-page px-3 text-sm text-ink">
            {occupationName(code)}
          </li>
        ))}
      </ul>
    </Card>
  );
}

function SkillsCard({ profile }: { profile: SeekerProfile }) {
  const { t } = useTranslation();
  return (
    <Card>
      <SectionTitle>{t('seekerProfile.view.skills')}</SectionTitle>
      {profile.skills.length > 0 ? (
        <>
          <ul className="mt-4 flex flex-wrap gap-2">
            {profile.skills.map((skill) => (
              <li key={skill} className="inline-flex min-h-9 items-center rounded-lg border border-line bg-page px-3 text-sm text-ink">
                {skill}
              </li>
            ))}
          </ul>
          <p className="mt-3 text-sm text-muted">{t('seekerProfile.view.skillsNote')}</p>
        </>
      ) : (
        <EmptyLine to="/seeker/profile/edit#work">{t('seekerProfile.view.noSkills')}</EmptyLine>
      )}
    </Card>
  );
}

function ExperienceCard({ profile }: { profile: SeekerProfile }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const monthText = useMonthText();
  const years = profile.experienceYears;
  return (
    <Card>
      <SectionTitle
        aside={
          years != null && years > 0 ? (
            <span className="font-semibold text-brand">
              {t('seekerProfile.view.totalYears', { count: years, years: formatNumber(years, language) })}
            </span>
          ) : undefined
        }
      >
        {t('seekerProfile.view.experience')}
      </SectionTitle>
      {profile.experiences.length > 0 ? (
        <ol className="mt-4 divide-y divide-line">
          {profile.experiences.map((job, index) => (
            <li key={`${job.jobTitle}-${job.startMonth}-${index}`} className="flex gap-3 py-4 first:pt-0 last:pb-0">
              <span className="grid size-11 shrink-0 place-items-center rounded-lg bg-brand-soft text-brand">
                <BriefcaseBusiness aria-hidden className="size-5" />
              </span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <p className="font-semibold text-ink">{job.jobTitle}</p>
                  {job.current && (
                    <span className="rounded-full bg-success-soft px-2.5 py-0.5 text-xs font-semibold text-success">
                      {t('seekerProfile.view.current')}
                    </span>
                  )}
                </div>
                {(job.employerName || job.place) && (
                  <p className="text-sm text-muted">{[job.employerName, job.place].filter(Boolean).join(' · ')}</p>
                )}
                <p className="text-sm text-muted">
                  {monthText(job.startMonth)} – {job.endMonth ? monthText(job.endMonth) : t('seekerProfile.view.present')}
                </p>
                {job.description && <p className="mt-2 text-sm text-ink">{job.description}</p>}
              </div>
            </li>
          ))}
        </ol>
      ) : (
        <EmptyLine to="/seeker/profile/edit#history">{t('seekerProfile.view.noExperience')}</EmptyLine>
      )}
    </Card>
  );
}

function StrengthCard({ profile }: { profile: SeekerProfile }) {
  const { t } = useTranslation();
  const complete = profile.completeness === 100;
  return (
    <Card className="space-y-4">
      <h2 className="text-lg font-bold text-ink">{t('seekerProfile.strength.title')}</h2>
      <div className="flex items-center gap-4">
        <CompletenessRing percent={profile.completeness} />
        <div>
          <p className="font-semibold text-ink">
            {complete ? t('seekerProfile.strength.complete') : t('seekerProfile.strength.almost')}
          </p>
          <p className="mt-1 text-sm text-muted">
            {complete ? t('seekerProfile.strength.completeText') : t('seekerProfile.strength.almostText')}
          </p>
        </div>
      </div>
      <MissingList missing={profile.missing} limit={3} />
    </Card>
  );
}

function PersonalCard({ profile }: { profile: SeekerProfile }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  return (
    <Card>
      <h2 className="text-lg font-bold text-ink">{t('seekerProfile.view.personal')}</h2>
      <dl className="mt-4 space-y-4">
        <Detail icon={Phone} label={t('seekerProfile.form.phone')}>
          {localDigits(profile.phone, language)}
        </Detail>
        <Detail icon={MapPin} label={t('seekerProfile.form.homeArea')}>
          {profile.homeArea}
        </Detail>
        <Detail icon={Languages} label={t('seekerProfile.form.languages')}>
          {profile.languages.length > 0
            ? profile.languages.map((code) => t(`seekerProfile.languages.${code}`)).join(', ')
            : t('common.notSet')}
        </Detail>
        <Detail icon={GraduationCap} label={t('seekerProfile.form.educationTitle')}>
          {profile.educationLevel ? (
            [t(`seekerProfile.educationLevels.${profile.educationLevel}`), profile.institution].filter(Boolean).join(' · ')
          ) : (
            <NotSet to="/seeker/profile/edit#education" />
          )}
        </Detail>
      </dl>
    </Card>
  );
}

function PreferencesCard({ profile }: { profile: SeekerProfile }) {
  const { t } = useTranslation();
  const wageText = useWageText();
  const wage = wageText(profile);
  return (
    <Card>
      <h2 className="text-lg font-bold text-ink">{t('seekerProfile.form.preferencesTitle')}</h2>
      <dl className="mt-4 space-y-4">
        <Detail icon={Wallet} label={t('seekerProfile.form.expectedWage')}>
          {wage ? <span className="text-lg font-bold">{wage}</span> : <NotSet to="/seeker/profile/edit#preferences" />}
        </Detail>
        <Detail icon={BriefcaseBusiness} label={t('seekerProfile.form.jobType')}>
          {profile.jobType ? t(`seekerProfile.jobTypes.${profile.jobType}`) : <NotSet to="/seeker/profile/edit#preferences" />}
        </Detail>
        <Detail icon={MapPin} label={t('seekerProfile.form.preferredArea')}>
          {profile.preferredArea ?? <NotSet to="/seeker/profile/edit#preferences" />}
        </Detail>
        <Detail icon={Clock} label={t('seekerProfile.form.shiftsTitle')}>
          {profile.shifts.length > 0 ? (
            profile.shifts.map((shift) => t(`seekerProfile.shiftNames.${shift}`)).join(', ')
          ) : (
            <Link
              to="/seeker/profile/edit#shifts"
              className="focus-ring inline-flex min-h-11 items-center gap-1.5 rounded font-semibold text-warning underline underline-offset-2"
            >
              <CalendarClock aria-hidden className="size-4" />
              {t('seekerProfile.view.addShifts')}
            </Link>
          )}
        </Detail>
      </dl>
    </Card>
  );
}

function PrivacyNote() {
  const { t } = useTranslation();
  return (
    <div className="rounded-2xl border border-brand/15 bg-brand-soft p-5">
      <p className="flex items-center gap-2 font-bold text-ink">
        <ShieldCheck aria-hidden className="size-5 text-brand" />
        {t('seekerProfile.privacy.title')}
      </p>
      <p className="mt-2 text-sm text-ink">{t('seekerProfile.privacy.text')}</p>
    </div>
  );
}

function Detail({ icon: Icon, label, children }: { icon: LucideIcon; label: string; children: ReactNode }) {
  return (
    <div className="flex gap-3">
      <Icon aria-hidden className="mt-0.5 size-5 shrink-0 text-muted" />
      <div className="min-w-0">
        <dt className="text-xs text-muted">{label}</dt>
        <dd className="font-medium break-words text-ink">{children}</dd>
      </div>
    </div>
  );
}

function NotSet({ to }: { to: string }) {
  const { t } = useTranslation();
  return (
    <Link to={to} className="focus-ring rounded font-normal text-muted underline underline-offset-2 hover:text-brand">
      {t('seekerProfile.view.addNow')}
    </Link>
  );
}

function EmptyLine({ to, children }: { to: string; children: ReactNode }) {
  const { t } = useTranslation();
  return (
    <p className="mt-3 text-sm text-muted">
      {children}{' '}
      <Link to={to} className="focus-ring rounded font-semibold text-brand underline underline-offset-2">
        {t('seekerProfile.view.addNow')}
      </Link>
    </p>
  );
}
