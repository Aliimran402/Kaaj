import { ArrowLeft, BriefcaseBusiness, Clock, GraduationCap, Languages, MapPin, Phone, UserRound, Wallet } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams, useSearchParams } from 'react-router';
import {
  Alert,
  Badge,
  Button,
  Card,
  Container,
  ErrorAlert,
  PageBanner,
  Spinner,
  TextAreaField,
} from '../../components/ui';
import { formatDate, formatNumber, localDigits } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { VerifiedSkillBadges } from '../documents/VerifiedSkillBadges';
import { useJob } from '../employer-jobs/api';
import { useJobText } from '../employer-jobs/jobText';
import { useOccupationName } from '../seeker-profile/api';
import { useExperienceText, useWageText } from '../seeker-profile/profileText';
import { useApplicant, useApplicantCounts, useApplicants, useDecide } from './api';
import { ApplicationStatusBadge, Timeline } from './parts';
import { APPLICANT_TABS, type ApplicantBrief, type ApplicantDetail, type ApplicantTab, type Decision } from './types';

const TABS = Object.keys(APPLICANT_TABS) as ApplicantTab[];

/**
 * View: the applicants of one of the employer's posts (/employer/jobs/:id/applicants): tabs by status, the list, and
 * the opened application with the phone number and the decisions. Opening an application marks it "viewed".
 */
export function ApplicantsPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const { id = '' } = useParams();
  const [params, setParams] = useSearchParams();
  const tab = (TABS as string[]).includes(params.get('tab') ?? '') ? (params.get('tab') as ApplicantTab) : 'TO_REVIEW';
  const openId = params.get('open');
  const job = useJob(id);
  const text = useJobText();
  const counts = useApplicantCounts(id);
  const list = useApplicants(id, APPLICANT_TABS[tab]);
  const occupationName = useOccupationName();
  const experienceText = useExperienceText();
  const title = job.data ? text.title(job.data) : '';
  usePageTitle(t('applications.applicants.title'));

  const select = (next: { tab?: ApplicantTab; open?: string | null }) => {
    const values: Record<string, string> = {};
    const nextTab = next.tab ?? tab;
    if (nextTab !== 'TO_REVIEW') values.tab = nextTab;
    const nextOpen = next.open === undefined ? openId : next.open;
    if (nextOpen) values.open = nextOpen;
    setParams(values, { replace: true });
  };
  const items = list.data?.pages.flatMap((page) => page.items) ?? [];

  if (job.isError) {
    return (
      <Container className="py-8">
        <ErrorAlert error={job.error} />
      </Container>
    );
  }
  return (
    <>
      <PageBanner title={t('applications.applicants.title')} subtitle={title}>
        <Link
          to={`/employer/jobs/${id}`}
          className="focus-ring mt-3 inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand"
        >
          <ArrowLeft aria-hidden className="size-4" />
          {t('applications.applicants.backToPost')}
        </Link>
      </PageBanner>
      <Container className="space-y-5 py-8 sm:py-10">
        <div role="tablist" aria-label={t('applications.applicants.tabs')} className="flex gap-2 overflow-x-auto pb-1">
          {TABS.map((name) => {
            const count = counts.data ? APPLICANT_TABS[name].reduce((sum, status) => sum + counts.data[status], 0) : null;
            return (
              <button
                key={name}
                type="button"
                role="tab"
                aria-selected={name === tab}
                onClick={() => select({ tab: name, open: null })}
                className={`focus-ring min-h-11 shrink-0 rounded-full border px-4 text-sm font-semibold whitespace-nowrap ${
                  name === tab ? 'border-brand bg-brand text-white' : 'border-line-strong bg-white text-ink hover:bg-brand-soft'
                }`}
              >
                {/* One text, so the count is read as part of the tab's name: "To review (3)" */}
                {count == null
                  ? t(`applications.applicants.tabNames.${name}`)
                  : `${t(`applications.applicants.tabNames.${name}`)} (${formatNumber(count, language)})`}
              </button>
            );
          })}
        </div>

        <div className="grid gap-6 lg:grid-cols-[22rem_minmax(0,1fr)] lg:items-start">
          <div className={openId ? 'max-lg:hidden' : ''}>
            {list.isPending ? (
              <Spinner />
            ) : list.isError ? (
              <ErrorAlert error={list.error} />
            ) : items.length === 0 ? (
              <Card className="text-center text-muted">{t(`applications.applicants.empty.${tab}`)}</Card>
            ) : (
              <ul className="space-y-3">
                {items.map((item) => {
                  const person = item.applicant;
                  return (
                    <li key={item.id}>
                      <button
                        type="button"
                        onClick={() => select({ open: item.id })}
                        aria-current={item.id === openId ? 'true' : undefined}
                        className={`focus-ring w-full rounded-xl border bg-white p-4 text-left hover:border-brand ${
                          item.id === openId ? 'border-brand ring-2 ring-brand/20' : 'border-line'
                        }`}
                      >
                        <span className="flex items-start justify-between gap-2">
                          <span className="font-semibold text-ink">
                            {person?.fullName ?? t('applications.applicants.noProfile')}
                          </span>
                          {item.status === 'APPLIED' ? (
                            <Badge>{t('applications.applicants.new')}</Badge>
                          ) : (
                            <ApplicationStatusBadge status={item.status} />
                          )}
                        </span>
                        {person && (
                          <span className="mt-1 block text-sm text-muted">
                            {[
                              occupationName(person.primaryOccupation),
                              person.experienceYears == null ? null : experienceText(person.experienceYears),
                              person.homeArea,
                            ]
                              .filter(Boolean)
                              .join(' · ')}
                          </span>
                        )}
                        <span className="mt-1 flex flex-wrap items-center gap-2 text-xs text-muted">
                          {t('applications.applicants.appliedOn', { date: formatDate(item.appliedAt, language) })}
                          {item.badges.length > 0 && (
                            <Badge tone="success">
                              {t('applications.applicants.verifiedCount', {
                                count: item.badges.length,
                                number: formatNumber(item.badges.length, language),
                              })}
                            </Badge>
                          )}
                        </span>
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
            {list.hasNextPage && (
              <Button
                variant="secondary"
                className="mt-3 w-full"
                loading={list.isFetchingNextPage}
                onClick={() => void list.fetchNextPage()}
              >
                {t('common.loadMore')}
              </Button>
            )}
          </div>

          {openId ? (
            <ApplicantPanel key={openId} applicationId={openId} onClose={() => select({ open: null })} />
          ) : (
            <Card className="text-center text-muted max-lg:hidden">
              <UserRound aria-hidden className="mx-auto size-9" />
              <p className="mt-2">{t('applications.applicants.choose')}</p>
            </Card>
          )}
        </div>
      </Container>
    </>
  );
}

function ApplicantPanel({ applicationId, onClose }: { applicationId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const detail = useApplicant(applicationId);
  if (detail.isPending) return <Spinner />;
  if (detail.isError) return <ErrorAlert error={detail.error} />;
  return <ApplicantDetailCard detail={detail.data} onClose={onClose} closeLabel={t('applications.applicants.backToList')} />;
}

function ApplicantDetailCard({
  detail,
  onClose,
  closeLabel,
}: {
  detail: ApplicantDetail;
  onClose: () => void;
  closeLabel: string;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const decide = useDecide(detail.id);
  const [note, setNote] = useState('');
  const person = detail.applicant;

  return (
    <Card className="space-y-5">
      <button
        type="button"
        onClick={onClose}
        className="focus-ring inline-flex min-h-11 items-center gap-1.5 rounded text-sm font-semibold text-brand lg:hidden"
      >
        <ArrowLeft aria-hidden className="size-4" />
        {closeLabel}
      </button>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-ink">{person?.fullName ?? t('applications.applicants.noProfile')}</h2>
          <p className="text-sm text-muted">
            {t('applications.applicants.appliedOn', { date: formatDate(detail.appliedAt, language) })}
          </p>
        </div>
        <ApplicationStatusBadge status={detail.status} />
      </div>

      {detail.phone ? (
        <a
          href={`tel:${detail.phone}`}
          className="focus-ring inline-flex min-h-11 items-center gap-2 rounded-lg border border-brand/30 bg-brand-soft px-4 font-semibold text-brand"
        >
          <Phone aria-hidden className="size-4" />
          {localDigits(detail.phone, language)}
        </a>
      ) : (
        detail.status === 'WITHDRAWN' && <Alert tone="info">{t('applications.applicants.withdrawnNote')}</Alert>
      )}

      {person && <ApplicantFacts person={person} />}
      {detail.badges.length > 0 && (
        <section>
          <h3 className="mb-2 text-sm font-semibold text-muted">{t('applications.applicants.badges')}</h3>
          <VerifiedSkillBadges badges={detail.badges} />
        </section>
      )}

      {detail.allowedDecisions.length > 0 && (
        <section className="space-y-3 border-t border-line pt-4">
          <h3 className="font-bold text-ink">{t('applications.applicants.decide')}</h3>
          <TextAreaField
            label={t('applications.applicants.note')}
            optional={t('common.optional')}
            hint={t('applications.applicants.noteHint')}
            rows={2}
            maxLength={300}
            value={note}
            onChange={(event) => setNote(event.target.value)}
          />
          <div className="flex flex-wrap gap-2">
            {detail.allowedDecisions.map((decision: Decision) => (
              <Button
                key={decision}
                variant={decision === 'NOT_SELECTED' ? 'danger' : decision === 'HIRED' ? 'primary' : 'secondary'}
                loading={decide.isPending && decide.variables?.status === decision}
                disabled={decide.isPending}
                onClick={() => decide.mutate({ status: decision, note }, { onSuccess: () => setNote('') })}
              >
                {t(`applications.applicants.decisions.${decision}`)}
              </Button>
            ))}
          </div>
          <ErrorAlert error={decide.error} />
        </section>
      )}

      <section className="border-t border-line pt-4">
        <h3 className="mb-3 font-bold text-ink">{t('applications.applicants.history')}</h3>
        <Timeline steps={detail.steps} />
      </section>
    </Card>
  );
}

function ApplicantFacts({ person }: { person: ApplicantBrief }) {
  const { t } = useTranslation();
  const occupationName = useOccupationName();
  const experienceText = useExperienceText();
  const wageText = useWageText();
  const wage = wageText(person);
  const occupations = [person.primaryOccupation, ...person.otherOccupations].map(occupationName).join(', ');
  return (
    <dl className="grid gap-3 sm:grid-cols-2">
      <Fact icon={BriefcaseBusiness} label={t('applications.applicants.occupations')}>
        {occupations}
        {person.experienceYears != null && <span className="block text-muted">{experienceText(person.experienceYears)}</span>}
      </Fact>
      <Fact icon={MapPin} label={t('seekerProfile.form.homeArea')}>
        {person.homeArea}
      </Fact>
      <Fact icon={Wallet} label={t('seekerProfile.form.expectedWage')}>
        {wage ?? t('common.notSet')}
      </Fact>
      <Fact icon={Clock} label={t('seekerProfile.form.shiftsTitle')}>
        {person.shifts.length > 0
          ? person.shifts.map((shift) => t(`seekerProfile.shiftNames.${shift}`)).join(', ')
          : t('common.notSet')}
        {person.jobType && <span className="block text-muted">{t(`seekerProfile.jobTypes.${person.jobType}`)}</span>}
      </Fact>
      <Fact icon={GraduationCap} label={t('seekerProfile.form.educationTitle')}>
        {person.educationLevel ? t(`seekerProfile.educationLevels.${person.educationLevel}`) : t('common.notSet')}
      </Fact>
      <Fact icon={Languages} label={t('seekerProfile.form.languages')}>
        {person.languages.length > 0
          ? person.languages.map((code) => t(`seekerProfile.languages.${code}`)).join(', ')
          : t('common.notSet')}
      </Fact>
      {person.skills.length > 0 && (
        <div className="sm:col-span-2">
          <dt className="mb-1.5 text-xs text-muted">{t('seekerProfile.form.skills')}</dt>
          <dd className="flex flex-wrap gap-2">
            {person.skills.map((skill) => (
              <span key={skill} className="rounded-lg border border-line bg-page px-2.5 py-1 text-sm text-ink">
                {skill}
              </span>
            ))}
          </dd>
        </div>
      )}
    </dl>
  );
}

function Fact({ icon: Icon, label, children }: { icon: typeof Phone; label: string; children: ReactNode }) {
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
