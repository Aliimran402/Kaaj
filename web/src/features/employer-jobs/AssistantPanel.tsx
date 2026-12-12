import { Ban, CircleCheck, CircleQuestionMark, Sparkles, WandSparkles } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FindingList } from '../../components/FindingList';
import { Alert, Badge, Button, Card, ErrorAlert, TextAreaField } from '../../components/ui';
import { LICENCE_CLASSES } from '../documents/types';
import { useJobDraft } from './api';
import { EXAMPLES, withLicence, withLine } from './draft';
import { useJobText } from './jobText';
import type { DraftQuestion, DraftQuestionCode, JobDraft } from './types';

const HOLIDAYS = ['FRIDAY', 'SATURDAY', 'ROTA'] as const;

/**
 * View: the job-post assistant (M3-5) at the top of "Post a job". The employer describes the job in one sentence and
 * sees a draft in Bangla and English, with questions (some answered with a tap) and warnings in plain words. "Use this
 * draft" fills the form below, where everything is checked and can be changed before publishing (context file §10.4).
 */
export function AssistantPanel({ onUse }: { onUse: (draft: JobDraft) => void }) {
  const { t, i18n } = useTranslation();
  const [text, setText] = useState('');
  const [draft, setDraft] = useState<JobDraft | null>(null);
  const [answered, setAnswered] = useState<DraftQuestionCode[]>([]);
  const [side, setSide] = useState<'bn' | 'en'>(i18n.resolvedLanguage === 'en' ? 'en' : 'bn');
  const ask = useJobDraft();
  const sentence = text.trim();

  function submit() {
    if (sentence.length < 3 || ask.isPending) return;
    ask.mutate(sentence, {
      onSuccess: (result) => {
        setDraft(result);
        setAnswered([]);
      },
    });
  }

  function answer(code: DraftQuestionCode, change: (draft: JobDraft) => JobDraft) {
    setDraft((current) => current && change(current));
    setAnswered((codes) => [...codes, code]);
  }

  return (
    <Card className="space-y-4 border-brand/30">
      <div className="flex items-start gap-3">
        <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-brand text-white">
          <Sparkles aria-hidden className="size-5" />
        </span>
        <div>
          <h2 className="font-bold text-ink">{t('assistant.title')}</h2>
          <p className="text-sm text-muted">{t('assistant.subtitle')}</p>
        </div>
      </div>

      <TextAreaField
        label={t('assistant.label')}
        hint={t('assistant.privacy')}
        rows={3}
        maxLength={500}
        placeholder={t('assistant.placeholder')}
        value={text}
        onChange={(event) => setText(event.target.value)}
        onKeyDown={(event) => {
          if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) submit();
        }}
      />
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-xs font-semibold text-muted">{t('assistant.examples')}</span>
        {EXAMPLES.map((example) => (
          <button
            key={example}
            type="button"
            onClick={() => setText(example)}
            className="focus-ring min-h-9 max-w-full truncate rounded-full border border-line-strong bg-white px-3 text-xs text-ink hover:bg-brand-soft"
          >
            {example}
          </button>
        ))}
      </div>
      <div className="flex flex-wrap items-center gap-3">
        <Button loading={ask.isPending} disabled={sentence.length < 3} onClick={submit}>
          <WandSparkles aria-hidden className="size-4" />
          {t('assistant.draft')}
        </Button>
        <span aria-live="polite" className="text-sm text-muted">
          {ask.isPending ? t('assistant.working') : ''}
        </span>
      </div>
      <ErrorAlert error={ask.error} />

      {draft && (
        <section aria-label={t('assistant.result')} className="space-y-4 border-t border-line pt-4">
          <p className="flex flex-wrap items-center gap-2 text-sm font-semibold text-ink">
            {t('assistant.result')}
            <Badge tone={draft.source === 'AI' ? 'brand' : 'neutral'}>{t(`assistant.source.${draft.source}`)}</Badge>
          </p>
          {draft.blocked && (
            <Alert tone="error">
              <p className="font-semibold">{t('assistant.blockedTitle')}</p>
              <p>{t('assistant.blocked')}</p>
            </Alert>
          )}
          {draft.source === 'TEMPLATE' && (
            <Alert tone="info">
              <p>{t('assistant.template')}</p>
            </Alert>
          )}

          {/* Bangla and English side by side; on phones one at a time, with a switch. */}
          <div role="group" aria-label={t('assistant.languages')} className="grid grid-cols-2 gap-1 rounded-xl bg-page p-1 md:hidden">
            {(['bn', 'en'] as const).map((language) => (
              <button
                key={language}
                type="button"
                aria-pressed={side === language}
                onClick={() => setSide(language)}
                className={`focus-ring min-h-11 rounded-lg text-sm font-semibold ${
                  side === language ? 'bg-white text-brand shadow-sm' : 'text-muted hover:text-ink'
                }`}
              >
                {t(`language.${language}`)}
              </button>
            ))}
          </div>
          <div className="grid gap-3 md:grid-cols-2">
            <DraftSide language="bn" title={draft.titleBn} description={draft.descriptionBn} hidden={side !== 'bn'} />
            <DraftSide language="en" title={draft.titleEn} description={draft.descriptionEn} hidden={side !== 'en'} />
          </div>

          <DraftFacts draft={draft} />

          {draft.questions.length > 0 && (
            <div className="space-y-2">
              <h3 className="flex items-center gap-2 text-sm font-semibold text-ink">
                <CircleQuestionMark aria-hidden className="size-4 text-brand" />
                {t('assistant.questionsTitle')}
              </h3>
              <ul className="space-y-2">
                {draft.questions.map((question, index) => (
                  <Question
                    key={`${question.code}-${index}`}
                    question={question}
                    answered={answered.includes(question.code)}
                    onAnswer={(change) => answer(question.code, change)}
                  />
                ))}
              </ul>
            </div>
          )}

          {draft.findings.length > 0 && (
            <div className="space-y-2">
              <h3 className="text-sm font-semibold text-ink">{t('assistant.findingsTitle')}</h3>
              <FindingList findings={draft.findings} compact />
            </div>
          )}

          <div className="flex flex-wrap items-center gap-3 border-t border-line pt-4">
            <Button disabled={draft.blocked} onClick={() => onUse(draft)}>
              {draft.blocked ? <Ban aria-hidden className="size-4" /> : <Sparkles aria-hidden className="size-4" />}
              {t('assistant.use')}
            </Button>
            <span className="text-sm text-muted">{t(draft.blocked ? 'assistant.useBlocked' : 'assistant.useHint')}</span>
          </div>
        </section>
      )}
    </Card>
  );
}

function DraftSide({
  language,
  title,
  description,
  hidden,
}: {
  language: 'bn' | 'en';
  title: string | null;
  description: string | null;
  hidden: boolean;
}) {
  const { t } = useTranslation();
  return (
    <div lang={language} className={`rounded-xl bg-page p-3 ${hidden ? 'max-md:hidden' : ''}`}>
      <p className="text-xs font-semibold text-muted">{t(`language.${language}`)}</p>
      <p className="mt-1 font-bold text-ink">{title || '—'}</p>
      {description && <p className="mt-1 text-sm leading-6 whitespace-pre-line text-ink">{description}</p>}
    </div>
  );
}

function DraftFacts({ draft }: { draft: JobDraft }) {
  const { t } = useTranslation();
  const text = useJobText();
  const wage = text.wage(draft);
  const facts: [string, string][] = [
    [t('employerJobs.facts.category'), text.occupation(draft.occupation)],
    [t('employerJobs.facts.openings'), draft.openings != null ? text.openings(draft.openings) : ''],
    [t('employerJobs.facts.wage'), wage ?? ''],
    [t('employerJobs.facts.shift'), draft.shift ? text.shift({ shift: draft.shift, hours: draft.hours }) : text.hours(draft.hours)],
    [t('employerJobs.facts.jobType'), draft.jobType ? t(`seekerProfile.jobTypes.${draft.jobType}`) : ''],
    [t('employerJobs.facts.place'), draft.areaName ?? ''],
    [t('employerJobs.facts.skills'), draft.skills.map((skill) => (text.language === 'en' ? skill.en : skill.bn)).join(', ')],
    [t('employerJobs.facts.documents'), draft.requiredDocuments.map(text.document).join(', ')],
  ];
  return (
    <dl className="grid gap-2 text-sm sm:grid-cols-2 lg:grid-cols-4">
      {facts.map(([label, value]) => (
        <div key={label} className="rounded-lg border border-line px-3 py-2">
          <dt className="text-xs text-muted">{label}</dt>
          <dd className={value ? 'font-semibold break-words text-ink' : 'text-muted'}>{value || t('assistant.missing')}</dd>
        </div>
      ))}
    </dl>
  );
}

/** One question, with tap answers for the weekly holiday, overtime and the driving licence. */
function Question({
  question,
  answered,
  onAnswer,
}: {
  question: DraftQuestion;
  answered: boolean;
  onAnswer: (change: (draft: JobDraft) => JobDraft) => void;
}) {
  const { t, i18n } = useTranslation();
  const [professional, setProfessional] = useState(true);
  // An answer goes into both descriptions, whatever language the app is in
  const bn = i18n.getFixedT('bn');
  const en = i18n.getFixedT('en');
  const wording = question.code === 'ai' ? (question.text ?? '') : t(`assistant.ask.${question.code}`);

  return (
    <li className="space-y-2 rounded-xl border border-line px-3 py-2 text-sm">
      <p className="text-ink">{wording}</p>
      {answered ? (
        <p className="flex items-center gap-1.5 font-semibold text-success">
          <CircleCheck aria-hidden className="size-4" />
          {t('assistant.answered')}
        </p>
      ) : question.code === 'holiday' ? (
        <Chips>
          {HOLIDAYS.map((day) => (
            <Chip
              key={day}
              onClick={() =>
                onAnswer((draft) => withLine(draft, bn(`assistant.answers.holiday.${day}`), en(`assistant.answers.holiday.${day}`)))
              }
            >
              {t(`assistant.answers.holiday.${day}`)}
            </Chip>
          ))}
        </Chips>
      ) : question.code === 'overtime' ? (
        <>
          <Chips>
            <Chip onClick={() => onAnswer((draft) => withLine(draft, bn('assistant.answers.overtime'), en('assistant.answers.overtime')))}>
              {t('assistant.answers.overtime')}
            </Chip>
          </Chips>
          <p className="text-xs text-muted">{t('assistant.overtimeHint')}</p>
        </>
      ) : question.code === 'licence' ? (
        <>
          <Chips>
            {LICENCE_CLASSES.map((licenceClass) => (
              <Chip key={licenceClass} onClick={() => onAnswer((draft) => withLicence(draft, licenceClass, professional))}>
                {t(`credential.classes.${licenceClass}`)}
              </Chip>
            ))}
            <Chip onClick={() => onAnswer((draft) => withLicence(draft, null, false))}>{t('employerJobs.form.noLicence')}</Chip>
          </Chips>
          <label className="flex min-h-11 cursor-pointer items-center gap-3">
            <input
              type="checkbox"
              className="size-5 accent-brand"
              checked={professional}
              onChange={(event) => setProfessional(event.target.checked)}
            />
            <span className="text-ink">{t('employerJobs.form.professionalLicence')}</span>
          </label>
        </>
      ) : (
        question.code !== 'ai' && <p className="text-xs text-muted">{t('assistant.fillInForm')}</p>
      )}
    </li>
  );
}

function Chips({ children }: { children: ReactNode }) {
  return <div className="flex flex-wrap gap-2">{children}</div>;
}

function Chip({ onClick, children }: { onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="focus-ring min-h-11 rounded-full border border-line-strong bg-white px-3 text-sm text-ink hover:bg-brand-soft"
    >
      {children}
    </button>
  );
}
