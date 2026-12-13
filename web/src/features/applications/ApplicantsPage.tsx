import { ArrowLeft, BriefcaseBusiness, Clock, GraduationCap, Languages, MapPin, Phone, UserRound, Wallet } from 'lucide-react';
import { type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams, useSearchParams } from 'react-router';
import { Alert, Badge, Button, Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { formatDate, formatNumber, localDigits } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { VerifiedSkillBadges } from '../documents/VerifiedSkillBadges';
import { useJob } from '../employer-jobs/api';
import { useJobText } from '../employer-jobs/jobText';
import { useRankedApplicants } from '../employer-applicants/api';
import { ApplicantMatchSection } from '../employer-applicants/ApplicantMatch';
import { DecisionPanel } from '../employer-applicants/DecisionPanel';
import { APPLICANT_SORTS, type ApplicantSort, type RankedApplicant } from '../employer-applicants/types';
import { GapChips, ReasonList, ScoreBar } from '../matching/parts';
import { useOccupationName } from '../seeker-profile/api';
import { useExperienceText, useWageText } from '../seeker-profile/profileText';
import { useApplicant, useApplicantCounts } from './api';
import { ApplicationStatusBadge, Timeline } from './parts';
import { APPLICANT_TABS, type ApplicantBrief, type ApplicantDetail, type ApplicantTab } from './types';

const TABS = Object.keys(APPLICANT_TABS) as ApplicantTab[];

/**
 * View: the applicants of one of the employer's posts (/employer/jobs/:id/applicants): tabs by status, the list
 * ranked by match (M3-2) with each person's score, top reasons and gaps, and the opened application with the phone
 * number, the whole match and the quick actions. Opening an application marks it "viewed".
 */
export function ApplicantsPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const { id = '' } = useParams();
  const [params, setParams] = useSearchParams();
  const tab = (TABS as string[]).includes(params.get('tab') ?? '') ? (params.get('tab') as ApplicantTab) : 'TO_REVIEW';
  const sort: ApplicantSort = params.get('sort') === 'applied' ? 'APPLIED' : 'MATCH';
  const openId = params.get('open');
  const job = useJob(id);
  const text = useJobText();
  const counts = useApplicantCounts(id);
  const list = useRankedApplicants(id, APPLICANT_TABS[tab], sort);
  const title = job.data ? text.title(job.data) : '';
  usePageTitle(t('applications.applicants.title'));

  const select = (next: { tab?: ApplicantTab; sort?: ApplicantSort; open?: string | null }) => {
    const values: Record<string, string> = {};
    const nextTab = next.tab ?? tab;
    if (nextTab !== 'TO_REVIEW') values.tab = nextTab;
    if ((next.sort ?? sort) === 'APPLIED') values.sort = 'applied';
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

        <div className="grid gap-6 lg:grid-cols-[24rem_minmax(0,1fr)] lg:items-start">
          <div className={`space-y-3 ${openId ? 'max-lg:hidden' : ''}`}>
            <div
              role="group"
              aria-label={t('applications.applicants.sort.label')}
              className="flex gap-1 rounded-xl border border-line bg-white p-1"
            >
              {APPLICANT_SORTS.map((name) => (
                <button
                  key={name}
                  type="button"
                  aria-pressed={name === sort}
                  onClick={() => select({ sort: name })}
                  className={`focus-ring min-h-11 flex-1 rounded-lg px-3 text-sm font-semibold transition-colors ${
                    name === sort ? 'bg-brand-soft text-brand' : 'text-muted hover:text-ink'
                  }`}
                >
                  {t(`applications.applicants.sort.${name}`)}
                </button>
              ))}
            </div>
            {list.isPending ? (
              <Spinner />
            ) : list.isError ? (
              <ErrorAlert error={list.error} />
            ) : items.length === 0 ? (
              <Card className="text-center text-muted">{t(`applications.applicants.empty.${tab}`)}</Card>
            ) : (
              <ul className="space-y-3">
                {items.map((item) => (
                  <ApplicantRow
                    key={item.applicationId}
                    item={item}
                    selected={item.applicationId === openId}
                    onOpen={() => select({ open: item.applicationId })}
                  />
                ))}
              </ul>
            )}
            {list.hasNextPage && (
              <Button
                variant="secondary"
                className="w-full"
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

/**
 * One applicant in the list: the name (a button that opens the application; it covers the card), the status, the
 * score with the top two reasons, and what they lack as chips.
 */
function ApplicantRow({ item, selected, onOpen }: { item: RankedApplicant; selected: boolean; onOpen: () => void }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const occupationName = useOccupationName();
  const experienceText = useExperienceText();
  const person = item.applicant;
  const name = person?.fullName ?? item.displayName ?? t('applications.applicants.noProfile');
  return (
    <li
      className={`relative rounded-xl border bg-white p-4 hover:border-brand ${
        selected ? 'border-brand ring-2 ring-brand/20' : 'border-line'
      }`}
    >
      <div className="flex items-start justify-between gap-2">
        <h2 className="min-w-0 font-semibold break-words text-ink">
          <button
            type="button"
            onClick={onOpen}
            aria-current={selected ? 'true' : undefined}
            className="focus-ring rounded text-left after:absolute after:inset-0 after:rounded-xl after:content-[''] hover:text-brand"
          >
            {name}
          </button>
        </h2>
        {item.status === 'APPLIED' ? (
          <Badge>{t('applications.applicants.new')}</Badge>
        ) : (
          <ApplicationStatusBadge status={item.status} />
        )}
      </div>
      {person && (
        <p className="mt-1 text-sm text-muted">
          {[
            occupationName(person.primaryOccupation),
            person.experienceYears == null ? null : experienceText(person.experienceYears),
            person.homeArea,
          ]
            .filter(Boolean)
            .join(' · ')}
        </p>
      )}
      {item.match && (
        <div className="mt-3 space-y-2">
          <ScoreBar score={item.match.score} />
          <ReasonList
            reasons={item.match.reasons}
            reader="employer"
            limit={2}
            label={t('applications.applicants.reasons')}
          />
          <GapChips gaps={item.match.gaps} limit={2} label={t('applications.applicants.gaps')} />
        </div>
      )}
      <p className="mt-2 flex flex-wrap items-center gap-2 text-xs text-muted">
        {t('applications.applicants.appliedOn', { date: formatDate(item.appliedAt, language) })}
        {item.badges.length > 0 && (
          <Badge tone="success">
            {t('applications.applicants.verifiedCount', {
              count: item.badges.length,
              number: formatNumber(item.badges.length, language),
            })}
          </Badge>
        )}
      </p>
    </li>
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

      {detail.status !== 'WITHDRAWN' && <ApplicantMatchSection applicationId={detail.id} />}
      {person && <ApplicantFacts person={person} />}
      {detail.badges.length > 0 && (
        <section>
          <h3 className="mb-2 text-sm font-semibold text-muted">{t('applications.applicants.badges')}</h3>
          <VerifiedSkillBadges badges={detail.badges} />
        </section>
      )}

      <DecisionPanel detail={detail} />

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
