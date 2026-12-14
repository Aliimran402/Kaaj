import {
  ArrowLeft,
  Ban,
  Bot,
  Building,
  CircleCheck,
  Flag,
  EyeOff,
  Inbox,
  MessageSquareWarning,
  ShieldExclamationPoint,
  UserX,
  type LucideIcon,
} from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FindingList } from '../../components/FindingList';
import { VerifiedBadge } from '../../components/VerificationBadges';
import { Alert, Badge, Button, Card, Container, ErrorAlert, PageBanner, Spinner, TextAreaField } from '../../components/ui';
import { formatDate, formatNumber } from '../../lib/format';
import {
  decisionNoteError,
  highlightParts,
  isKnownCode,
  JOB_DECISIONS,
  MESSAGE_DECISIONS,
  NOTE_MAX,
  type CaseDecision,
} from '../../lib/trust';
import { usePageTitle } from '../../lib/usePageTitle';
import { JobStatusBadge } from '../employer-jobs/parts';
import { useJobText } from '../employer-jobs/jobText';
import type { StatusReason } from '../employer-jobs/types';
import { useCase, useCaseCounts, useCaseDecision, useCases } from './api';
import {
  CASE_STATUSES,
  type CaseDetail,
  type CaseStatus,
  type CaseSummary,
  type MessageBrief,
  type PersonBrief,
  type ScamAssessment,
} from './types';

/**
 * View: the admin's moderation queue (M3-6): posts that screening held back or blocked, posts job seekers reported,
 * and chat messages the other person reported (M3-4), most reported first. The panel beside it shows the post with its
 * red flags highlighted, the rule hits, the AI check and its reason, the reports and the employer; or the message with
 * the few before it and both people. Every decision needs a note, kept in the audit log.
 */
export function AdminCasesPage() {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  usePageTitle(t('cases.title'));
  const [status, setStatus] = useState<CaseStatus>('OPEN');
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const queue = useCases(status);
  const counts = useCaseCounts();
  const items = queue.data?.pages.flatMap((page) => page.items) ?? [];

  function chooseTab(tab: CaseStatus) {
    setStatus(tab);
    setSelectedId(null);
    setNotice(null);
  }

  return (
    <>
      <PageBanner title={t('cases.title')} subtitle={t('cases.subtitle')} />
      <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[22rem_minmax(0,1fr)] lg:items-start">
        {/* On phones the list and the selected case take turns; on wide screens they sit side by side. */}
        <Card className={`p-3 sm:p-4 ${selectedId ? 'max-lg:hidden' : ''}`}>
          <div role="group" aria-label={t('cases.queueLabel')} className="grid grid-cols-3 gap-1 rounded-xl bg-page p-1">
            {CASE_STATUSES.map((tab) => (
              <button
                key={tab}
                type="button"
                aria-pressed={status === tab}
                onClick={() => chooseTab(tab)}
                className={`focus-ring min-h-11 rounded-lg px-1 text-sm font-semibold transition-colors ${
                  status === tab ? 'bg-white text-brand shadow-sm' : 'text-muted hover:text-ink'
                }`}
              >
                {t(`cases.tabs.${tab}`)} <span className="font-normal">({formatNumber(counts.data?.[tab] ?? 0, language)})</span>
              </button>
            ))}
          </div>

          {notice && (
            <Alert tone="success" className="mt-3">
              <p>{notice}</p>
            </Alert>
          )}

          {queue.isPending && <Spinner />}
          {queue.isError && (
            <div className="mt-3">
              <ErrorAlert error={queue.error} />
            </div>
          )}
          {queue.isSuccess && items.length === 0 && (
            <p className="flex flex-col items-center gap-2 py-12 text-sm text-muted">
              <Inbox aria-hidden className="size-8" />
              {t('cases.empty')}
            </p>
          )}
          <ul className="mt-3 space-y-2">
            {items.map((item) => (
              <li key={item.id}>
                <CaseRow
                  item={item}
                  selected={selectedId === item.id}
                  onSelect={() => {
                    setSelectedId(item.id);
                    setNotice(null);
                  }}
                />
              </li>
            ))}
          </ul>
          {queue.hasNextPage && (
            <Button
              variant="ghost"
              className="mt-2 w-full"
              loading={queue.isFetchingNextPage}
              onClick={() => void queue.fetchNextPage()}
            >
              {t('common.loadMore')}
            </Button>
          )}
        </Card>

        {selectedId ? (
          <CasePanel
            key={selectedId}
            id={selectedId}
            onBack={() => setSelectedId(null)}
            onDone={(message) => {
              setNotice(message);
              setSelectedId(null);
            }}
          />
        ) : (
          <Card className="flex flex-col items-center gap-3 py-16 text-center text-muted max-lg:hidden">
            <ShieldExclamationPoint aria-hidden className="size-10" />
            <p>{t('cases.select')}</p>
          </Card>
        )}
      </Container>
    </>
  );
}

function CaseRow({ item, selected, onSelect }: { item: CaseSummary; selected: boolean; onSelect: () => void }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const jobTitle = (language === 'en' ? item.jobTitleEn : item.jobTitleBn) || item.jobTitleBn;
  const isMessage = item.subjectType === 'MESSAGE';
  const title = isMessage
    ? item.messagePreview
      ? `“${item.messagePreview}”`
      : t('cases.message.gone')
    : jobTitle || t('cases.noPost');
  return (
    <button
      type="button"
      aria-current={selected || undefined}
      onClick={onSelect}
      className={`focus-ring w-full space-y-1.5 rounded-xl border p-3 text-left transition-colors ${
        selected ? 'border-brand bg-brand-soft' : 'border-line bg-white hover:border-brand/40'
      }`}
    >
      <span className="block truncate font-semibold text-ink">{title}</span>
      {isMessage
        ? jobTitle && (
            <span className="block truncate text-xs text-muted">{t('cases.message.inChat', { job: jobTitle })}</span>
          )
        : item.employerName && <span className="block truncate text-xs text-muted">{item.employerName}</span>}
      <span className="flex flex-wrap gap-1">
        {isMessage && (
          <Badge tone="brand">
            <MessageSquareWarning aria-hidden className="size-3" />
            {t('cases.message.badge')}
          </Badge>
        )}
        {item.screening === 'BLOCK' && <Badge tone="danger">{t('cases.screening.BLOCK')}</Badge>}
        {item.screening === 'REVIEW' && <Badge tone="warning">{t('cases.screening.REVIEW')}</Badge>}
        {item.reportCount > 0 && (
          <Badge tone="danger">
            <Flag aria-hidden className="size-3" />
            {t('cases.reports', { count: item.reportCount, number: formatNumber(item.reportCount, language) })}
          </Badge>
        )}
        {item.codes.filter(isKnownCode).map((code) => (
          <Badge key={code} tone="neutral">
            {t(`findings.short.${code}`)}
          </Badge>
        ))}
      </span>
      <span className="block text-xs text-muted">
        {item.decidedAt
          ? `${t(`cases.decisions.${item.decision ?? 'DISMISS'}`)} · ${formatDate(item.decidedAt, language)}`
          : `${t('cases.opened')}: ${formatDate(item.createdAt, language)}`}
      </span>
    </button>
  );
}

function CasePanel({ id, onBack, onDone }: { id: string; onBack: () => void; onDone: (message: string) => void }) {
  const { t } = useTranslation();
  const item = useCase(id);
  return (
    <Card className="space-y-6">
      <Button variant="ghost" className="-mt-2 -ml-2 px-2 lg:hidden" onClick={onBack}>
        <ArrowLeft aria-hidden className="size-4" />
        {t('cases.back')}
      </Button>
      {item.isPending && <Spinner />}
      {item.isError && <ErrorAlert error={item.error} />}
      {item.isSuccess && <CaseView detail={item.data} onDone={onDone} />}
    </Card>
  );
}

function CaseView({ detail, onDone }: { detail: CaseDetail; onDone: (message: string) => void }) {
  const { t } = useTranslation();
  const text = useJobText();
  const { job, employer } = detail;
  const isMessage = detail.subjectType === 'MESSAGE';
  // The rule findings' quotes and the AI's red flags, highlighted in the post
  const quotes = [...detail.findings.map((finding) => finding.quote), ...(detail.aiAssessment?.redFlags ?? [])];

  return (
    <>
      {isMessage ? (
        <MessageCase message={detail.message} quotes={quotes} />
      ) : job ? (
        <section aria-labelledby="case-post" className="space-y-3">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <h2 id="case-post" className="min-w-0 text-xl font-bold break-words text-ink">
              <Highlighted text={text.title(job)} quotes={quotes} />
            </h2>
            <JobStatusBadge status={job.status} reason={job.statusReason as StatusReason | null} />
          </div>
          <dl className="grid gap-2 text-sm sm:grid-cols-3">
            <Fact label={t('employerJobs.facts.wage')} value={text.wage(job) ?? ''} />
            <Fact label={t('employerJobs.facts.shift')} value={text.hours(job.hours)} />
            <Fact label={t('employerJobs.facts.place')} value={job.areaName ?? ''} />
          </dl>
          <PostText language="bn" title={job.titleBn} description={job.descriptionBn} quotes={quotes} />
          {(job.titleEn !== job.titleBn || job.descriptionEn !== job.descriptionBn) && (
            <PostText language="en" title={job.titleEn} description={job.descriptionEn} quotes={quotes} />
          )}
        </section>
      ) : (
        <Alert tone="warning">
          <p>{t('cases.noPost')}</p>
        </Alert>
      )}

      {detail.findings.length > 0 && (
        <section aria-labelledby="case-rules" className="space-y-2">
          <h3 id="case-rules" className="font-bold text-ink">
            {t('cases.rulesTitle')}
          </h3>
          <FindingList findings={detail.findings} />
        </section>
      )}

      {!isMessage && <AiCheck assessment={detail.aiAssessment} />}

      <section aria-labelledby="case-reports" className="space-y-2">
        <h3 id="case-reports" className="font-bold text-ink">
          {t('cases.reportsTitle')} ({formatNumber(detail.reports.length, text.language)})
        </h3>
        {detail.reports.length === 0 ? (
          <p className="text-sm text-muted">{t('cases.noReports')}</p>
        ) : (
          <ul className="space-y-2">
            {detail.reports.map((report, index) => (
              <li key={index} className="rounded-xl border border-line px-3 py-2 text-sm">
                <p className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-semibold text-ink">{t(`report.reasons.${report.reason}`)}</span>
                  <span className="text-xs text-muted">{formatDate(report.createdAt, text.language)}</span>
                </p>
                {report.details && <p className="mt-1 whitespace-pre-line text-ink">{report.details}</p>}
              </li>
            ))}
          </ul>
        )}
      </section>

      {employer && (
        <section aria-labelledby="case-employer" className="space-y-2">
          <h3 id="case-employer" className="font-bold text-ink">
            {t('cases.employerTitle')}
          </h3>
          <div className="flex flex-wrap items-center gap-2 text-sm">
            <Building aria-hidden className="size-4 text-muted" />
            <span className="font-semibold text-ink">{employer.name}</span>
            <VerifiedBadge verified={employer.verified} />
            {employer.ownerActive ? (
              <Badge tone="success">{t('account.status.ACTIVE')}</Badge>
            ) : (
              <Badge tone="danger">{t('account.status.SUSPENDED')}</Badge>
            )}
          </div>
          {employer.ownerEmail && <p className="text-sm break-words text-muted">{employer.ownerEmail}</p>}
        </section>
      )}

      {detail.status === 'OPEN' ? (
        <DecisionForm detail={detail} onDone={onDone} />
      ) : (
        <Alert tone={detail.status === 'REMOVED' ? 'error' : 'info'}>
          <p className="font-semibold">
            {t(`cases.decisions.${detail.decision ?? 'DISMISS'}`)} · {formatDate(detail.decidedAt, text.language)}
          </p>
          {detail.note && <p>{detail.note}</p>}
        </Alert>
      )}
    </>
  );
}

/** A reported chat message: who wrote it to whom, about which job, and the messages before it. */
function MessageCase({ message, quotes }: { message: MessageBrief | null; quotes: readonly (string | null)[] }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  if (!message) {
    return (
      <Alert tone="warning">
        <p>{t('cases.message.gone')}</p>
      </Alert>
    );
  }
  const jobTitle = (language === 'en' ? message.jobTitleEn : message.jobTitleBn) || message.jobTitleBn;
  return (
    <section aria-labelledby="case-message" className="space-y-4">
      <div className="space-y-1">
        <h2 id="case-message" className="flex items-center gap-2 text-xl font-bold text-ink">
          <MessageSquareWarning aria-hidden className="size-5 text-danger" />
          {t('cases.message.title')}
        </h2>
        {jobTitle && <p className="text-sm text-muted">{t('cases.message.inChat', { job: jobTitle })}</p>}
      </div>
      <dl className="grid gap-2 text-sm sm:grid-cols-2">
        <Person label={t('cases.message.from')} person={message.sender} />
        <Person label={t('cases.message.to')} person={message.recipient} />
      </dl>
      <div>
        <h3 className="mb-2 text-sm font-semibold text-muted">{t('cases.message.before')}</h3>
        {message.before.length === 0 ? (
          <p className="text-sm text-muted">{t('cases.message.noBefore')}</p>
        ) : (
          <ol className="space-y-1.5 text-sm">
            {message.before.map((line, index) => (
              <li key={index} className={`flex ${line.fromSender ? 'justify-start' : 'justify-end'}`}>
                <p className="max-w-[85%] rounded-xl bg-page px-3 py-1.5">
                  <span className="block text-xs text-muted">
                    {line.fromSender ? t('cases.message.from') : t('cases.message.to')} ·{' '}
                    {formatDate(line.createdAt, language)}
                  </span>
                  {line.removed ? (
                    <span className="text-muted italic">{t('cases.message.removed')}</span>
                  ) : (
                    <span className="break-words whitespace-pre-wrap text-ink">{line.body}</span>
                  )}
                </p>
              </li>
            ))}
          </ol>
        )}
      </div>
      <div className="rounded-xl border-2 border-danger/40 bg-white p-3">
        <p className="text-xs font-semibold text-danger">
          {t('cases.message.reported')} · {formatDate(message.createdAt, language)}
        </p>
        <p className="mt-1 break-words whitespace-pre-wrap text-ink">
          <Highlighted text={message.body} quotes={quotes} />
        </p>
        {message.masked && (
          <p className="mt-1 flex items-center gap-1 text-xs text-muted">
            <EyeOff aria-hidden className="size-3.5 shrink-0" />
            {t('messaging.chat.masked')}
          </p>
        )}
        {message.removed && <Badge tone="danger">{t('cases.message.removed')}</Badge>}
      </div>
    </section>
  );
}

function Person({ label, person }: { label: string; person: PersonBrief }) {
  const { t } = useTranslation();
  return (
    <div className="rounded-lg border border-line px-3 py-2">
      <dt className="text-xs text-muted">{label}</dt>
      <dd className="space-y-1">
        <span className="block font-semibold break-words text-ink">{person.email ?? t('cases.notGiven')}</span>
        <span className="flex flex-wrap gap-1">
          <Badge tone="neutral">{t(`cases.message.role.${person.role}`)}</Badge>
          {person.active ? (
            <Badge tone="success">{t('account.status.ACTIVE')}</Badge>
          ) : (
            <Badge tone="danger">{t('account.status.SUSPENDED')}</Badge>
          )}
        </span>
      </dd>
    </div>
  );
}

function Fact({ label, value }: { label: string; value: string }) {
  const { t } = useTranslation();
  return (
    <div className="rounded-lg border border-line px-3 py-2">
      <dt className="text-xs text-muted">{label}</dt>
      <dd className={value ? 'font-semibold text-ink' : 'text-muted'}>{value || t('cases.notGiven')}</dd>
    </div>
  );
}

function PostText({
  language,
  title,
  description,
  quotes,
}: {
  language: 'bn' | 'en';
  title: string;
  description: string | null;
  quotes: readonly (string | null)[];
}) {
  const { t } = useTranslation();
  return (
    <div lang={language} className="rounded-xl bg-page p-3 text-sm">
      <p className="text-xs font-semibold text-muted">{t(`language.${language}`)}</p>
      <p className="mt-1 font-bold text-ink">
        <Highlighted text={title} quotes={quotes} />
      </p>
      {description && (
        <p className="mt-1 leading-6 whitespace-pre-line text-ink">
          <Highlighted text={description} quotes={quotes} />
        </p>
      )}
    </div>
  );
}

/** The text with the red flags marked (a yellow background, and read out as "highlighted" by screen readers). */
function Highlighted({ text, quotes }: { text: string; quotes: readonly (string | null | undefined)[] }) {
  return (
    <>
      {highlightParts(text, quotes).map((part, index) =>
        part.hit ? (
          <mark key={index} className="rounded bg-warning-soft px-0.5 font-semibold text-danger">
            {part.text}
          </mark>
        ) : (
          <span key={index}>{part.text}</span>
        ),
      )}
    </>
  );
}

function AiCheck({ assessment }: { assessment: ScamAssessment | null }) {
  const { t } = useTranslation();
  const flags: [boolean | null, string][] = assessment
    ? [
        [assessment.asksApplicantsForMoney, t('cases.ai.asksForMoney')],
        [assessment.movesContactOffPlatform, t('cases.ai.offPlatform')],
        [assessment.overseasJob, t('cases.ai.overseas')],
      ]
    : [];
  return (
    <section aria-labelledby="case-ai" className="space-y-2">
      <h3 id="case-ai" className="flex items-center gap-2 font-bold text-ink">
        <Bot aria-hidden className="size-4" />
        {t('cases.ai.title')}
      </h3>
      {!assessment ? (
        <p className="text-sm text-muted">{t('cases.ai.none')}</p>
      ) : (
        <div className="space-y-2 rounded-xl border border-line p-3 text-sm">
          {assessment.risk && (
            <p className="flex items-center gap-2">
              <span className="text-muted">{t('cases.ai.risk')}</span>
              <Badge tone={assessment.risk === 'HIGH' ? 'danger' : assessment.risk === 'MEDIUM' ? 'warning' : 'success'}>
                {t(`cases.ai.risks.${assessment.risk}`)}
              </Badge>
            </p>
          )}
          {flags.some(([value]) => value) && (
            <ul className="flex flex-wrap gap-1.5">
              {flags
                .filter(([value]) => value)
                .map(([, label]) => (
                  <li key={label}>
                    <Badge tone="warning">{label}</Badge>
                  </li>
                ))}
            </ul>
          )}
          {assessment.licenceNumber && (
            <p>
              <span className="text-muted">{t('cases.ai.licence')}: </span>
              <span className="font-semibold text-ink">{assessment.licenceNumber}</span>
            </p>
          )}
          {assessment.reasonForModerator && (
            <p className="text-ink">
              <span className="text-muted">{t('cases.ai.reason')}: </span>
              {assessment.reasonForModerator}
            </p>
          )}
          <p className="text-xs text-muted">{t('cases.ai.advice')}</p>
        </div>
      )}
    </section>
  );
}

const DECISION_STYLE: Record<CaseDecision, { icon: LucideIcon; variant: 'danger' | 'secondary' }> = {
  REMOVE_POST: { icon: Ban, variant: 'danger' },
  SUSPEND_EMPLOYER: { icon: UserX, variant: 'danger' },
  REMOVE_MESSAGE: { icon: Ban, variant: 'danger' },
  SUSPEND_SENDER: { icon: UserX, variant: 'danger' },
  DISMISS: { icon: CircleCheck, variant: 'secondary' },
};

/** The three decisions for a post or a message; each needs a note of 3 to 500 characters, like on the server. */
function DecisionForm({ detail, onDone }: { detail: CaseDetail; onDone: (message: string) => void }) {
  const { t } = useTranslation();
  const decide = useCaseDecision();
  const [note, setNote] = useState('');
  const [noteError, setNoteError] = useState<string | undefined>();
  const isMessage = detail.subjectType === 'MESSAGE';
  const decisions = isMessage ? MESSAGE_DECISIONS : JOB_DECISIONS;

  function send(decision: CaseDecision) {
    if (decide.isPending) return;
    const problem = decisionNoteError(note);
    if (problem) {
      setNoteError(t(problem, { max: NOTE_MAX }));
      return;
    }
    decide.mutate(
      { id: detail.id, decision, note: note.trim() },
      { onSuccess: () => onDone(t(`cases.done.${decision}`)) },
    );
  }

  return (
    <div className="space-y-4 border-t border-line pt-5">
      <TextAreaField
        label={t('cases.noteLabel')}
        hint={t('cases.noteHint')}
        error={noteError}
        rows={3}
        maxLength={NOTE_MAX}
        value={note}
        onChange={(event) => {
          setNote(event.target.value);
          setNoteError(undefined);
        }}
      />
      <ErrorAlert error={decide.error} />
      <div className="flex flex-col gap-3 sm:flex-row sm:flex-wrap">
        {decisions.map((decision) => {
          const { icon: Icon, variant } = DECISION_STYLE[decision];
          return (
            <Button
              key={decision}
              variant={variant}
              loading={decide.isPending && decide.variables?.decision === decision}
              disabled={decide.isPending && decide.variables?.decision !== decision}
              onClick={() => send(decision)}
            >
              <Icon aria-hidden className="size-4" />
              {isMessage && decision === 'DISMISS' ? t('cases.dismissMessage') : t(`cases.actions.${decision}`)}
            </Button>
          );
        })}
      </div>
      <p className="text-xs text-muted">{t(isMessage ? 'cases.messageActionsHint' : 'cases.actionsHint')}</p>
    </div>
  );
}
