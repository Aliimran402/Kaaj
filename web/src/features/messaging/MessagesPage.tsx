import { ArrowLeft, Ban, EyeOff, Flag, Lock, MessageCircle, Send, ShieldCheck } from 'lucide-react';
import { useEffect, useId, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { Alert, Badge, Button, ButtonLink, Card, Container, ErrorAlert, Spinner } from '../../components/ui';
import { formatNumber } from '../../lib/format';
import { usePageTitle } from '../../lib/usePageTitle';
import { ApplicationStatusBadge } from '../applications/parts';
import { useCurrentUser } from '../auth/api';
import { ReportForm } from '../jobs/ReportButton';
import { useConversation, useConversations, useMessages, useReadConversation, useSendMessage } from './api';
import { formatWhen, jobTitle } from './notificationText';
import { MAX_MESSAGE_LENGTH, type Conversation, type Message } from './types';

/**
 * M3-4: chat between an employer and a shortlisted job seeker. Wide screens show the conversations and the open one
 * side by side; phones show one at a time (/messages, then /messages/:id).
 */
export function MessagesPage() {
  const { t } = useTranslation();
  const { id } = useParams();
  usePageTitle(t('messaging.chat.title'));

  return (
    <Container className={id ? 'py-3 lg:py-7' : 'py-5 sm:py-7'}>
      <div className={id ? 'max-lg:sr-only' : ''}>
        <h1 className="page-title">{t('messaging.chat.title')}</h1>
        <p className="mt-1 text-muted">{t('messaging.chat.subtitle')}</p>
      </div>
      <div className={`grid grid-cols-1 items-start gap-4 lg:mt-5 lg:grid-cols-[21rem_minmax(0,1fr)] ${id ? '' : 'mt-5'}`}>
        <div className={id ? 'max-lg:hidden' : ''}>
          <ConversationList selectedId={id} />
        </div>
        <div className={id ? '' : 'max-lg:hidden'}>
          {id ? (
            <Thread key={id} id={id} />
          ) : (
            <Card className="flex flex-col items-center gap-3 border-dashed bg-transparent py-16 text-center text-muted">
              <MessageCircle aria-hidden className="size-10 text-brand" />
              <p>{t('messaging.chat.pick')}</p>
            </Card>
          )}
        </div>
      </div>
    </Container>
  );
}

// ---- the conversations

function ConversationList({ selectedId }: { selectedId: string | undefined }) {
  const { t } = useTranslation();
  const { user } = useCurrentUser();
  const conversations = useConversations();

  if (conversations.isPending) return <Spinner />;
  if (conversations.isError) return <ErrorAlert error={conversations.error} />;
  if (conversations.data.length === 0) {
    const seeker = user?.role === 'SEEKER';
    return (
      <Card className="space-y-4 text-center">
        <MessageCircle aria-hidden className="mx-auto size-10 text-brand" />
        <p className="text-muted">{seeker ? t('messaging.chat.emptySeeker') : t('messaging.chat.emptyEmployer')}</p>
        <ButtonLink to={seeker ? '/seeker/applications' : '/employer/jobs'} variant="secondary">
          {seeker ? t('nav.myApplications') : t('nav.myJobs')}
        </ButtonLink>
      </Card>
    );
  }
  return (
    <nav aria-label={t('messaging.chat.listLabel')}>
      <ul className="divide-y divide-line overflow-hidden rounded-2xl border border-line bg-white">
        {conversations.data.map((conversation) => (
          <li key={conversation.id}>
            <ConversationItem conversation={conversation} selected={conversation.id === selectedId} />
          </li>
        ))}
      </ul>
    </nav>
  );
}

function ConversationItem({ conversation, selected }: { conversation: Conversation; selected: boolean }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const name = conversation.otherName ?? t('messaging.notifications.someone');
  const title = jobTitle(conversation, language);
  const last = conversation.lastMessage;
  return (
    <Link
      to={`/messages/${conversation.id}`}
      aria-current={selected ? 'page' : undefined}
      className={`focus-ring flex gap-3 px-4 py-3 hover:bg-brand-soft/60 ${selected ? 'bg-brand-soft' : ''}`}
    >
      <Initial name={name} />
      <span className="min-w-0 flex-1">
        <span className="flex items-baseline justify-between gap-2">
          <span className={`wrap-anywhere text-ink ${conversation.unread > 0 ? 'font-bold' : 'font-semibold'}`}>{name}</span>
          <span className="shrink-0 text-xs text-muted">{formatWhen(conversation.lastAt, language)}</span>
        </span>
        <span className="block wrap-anywhere text-xs text-muted">
          {t(`messaging.chat.role.${conversation.otherRole}`)}
          {title && ` · ${title}`}
        </span>
        <span className="mt-0.5 flex items-center justify-between gap-2">
          <span className={`line-clamp-3 wrap-anywhere text-sm ${conversation.unread > 0 ? 'font-medium text-ink' : 'text-muted'}`}>
            {last
              ? conversation.lastMine
                ? t('messaging.chat.you', { text: last })
                : last
              : t('messaging.chat.noMessages')}
          </span>
          {conversation.unread > 0 && (
            <Badge tone="danger">{t('messaging.chat.unread', { number: formatNumber(conversation.unread, language) })}</Badge>
          )}
        </span>
      </span>
    </Link>
  );
}

function Initial({ name }: { name: string }) {
  return (
    <span
      aria-hidden
      className="flex size-10 shrink-0 items-center justify-center rounded-full bg-brand-soft font-bold text-brand"
    >
      {Array.from(name.trim())[0]?.toUpperCase() ?? '?'}
    </span>
  );
}

// ---- one conversation

function Thread({ id }: { id: string }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const conversation = useConversation(id);
  const messages = useMessages(id);
  const { mutate: markRead } = useReadConversation();
  const listRef = useRef<HTMLDivElement>(null);
  // The message whose report form is open, if any.
  const [reporting, setReporting] = useState<string | null>(null);

  // Older pages come later from the server; on screen they go above.
  const items: Message[] = [...(messages.data?.pages ?? [])].reverse().flatMap((page) => page.items);
  const newest = items.at(-1);

  // A new message from the other side is read as soon as it shows up here.
  useEffect(() => {
    if (newest && !newest.mine) markRead(id);
  }, [id, newest?.id, newest?.mine, markRead]); // eslint-disable-line react-hooks/exhaustive-deps

  // Keep the newest message in view (not when older ones are loaded above).
  useEffect(() => {
    const list = listRef.current;
    if (list) list.scrollTop = list.scrollHeight;
  }, [newest?.id]);

  if (conversation.isPending) return <Spinner />;
  if (conversation.isError) return <ErrorAlert error={conversation.error} />;
  const chat = conversation.data;
  const name = chat.otherName ?? t('messaging.notifications.someone');
  const title = jobTitle(chat, language);

  return (
    <Card className="flex flex-col p-0 sm:p-0">
      <header className="flex flex-wrap items-center gap-x-3 gap-y-1 border-b border-line px-4 py-2 sm:px-5">
        <Link
          to="/messages"
          className="focus-ring -ml-1 inline-flex min-h-11 items-center gap-1 rounded text-sm font-semibold text-brand lg:hidden"
        >
          <ArrowLeft aria-hidden className="size-4" />
          {t('messaging.chat.back')}
        </Link>
        <div className="flex min-w-0 flex-1 basis-full items-center gap-3 max-sm:order-last sm:basis-auto">
          <Initial name={name} />
          <div className="min-w-0">
            <h2 className="text-lg font-bold text-ink">{name}</h2>
            <p className="text-sm text-muted">
              {t(`messaging.chat.role.${chat.otherRole}`)}
              {title && ` · ${t('messaging.chat.about', { job: title })}`}
            </p>
          </div>
        </div>
        <ApplicationStatusBadge status={chat.status} />
      </header>

      <div ref={listRef} className="max-h-[max(15rem,50dvh)] min-h-52 overflow-y-auto overscroll-contain bg-brand-soft/35 p-4 sm:min-h-64 sm:p-5" aria-live="polite">
        {messages.hasNextPage && (
          <div className="pb-3 text-center">
            <Button variant="ghost" loading={messages.isFetchingNextPage} onClick={() => void messages.fetchNextPage()}>
              {t('messaging.chat.older')}
            </Button>
          </div>
        )}
        {messages.isPending ? (
          <Spinner />
        ) : messages.isError ? (
          <ErrorAlert error={messages.error} />
        ) : items.length === 0 ? (
          <p className="py-16 text-center text-muted">{t('messaging.chat.noMessages')}</p>
        ) : (
          <ol aria-label={t('messaging.chat.title')} className="space-y-2 pb-2">
            {items.map((message) => (
              <Bubble
                key={message.id}
                message={message}
                otherName={name}
                reporting={reporting === message.id}
                onReport={(report) => setReporting(report ? message.id : null)}
              />
            ))}
          </ol>
        )}
      </div>

      <div className="space-y-2 border-t border-line px-3 py-3 sm:px-5">
        <p className="flex items-start gap-2 text-xs text-muted">
          <ShieldCheck aria-hidden className="mt-0.5 size-4 shrink-0 text-brand" />
          {t('messaging.chat.privacy')}
        </p>
        {chat.open ? (
          <Composer id={id} />
        ) : (
          <Alert tone="info">
            <p className="flex items-center gap-2">
              <Lock aria-hidden className="size-4 shrink-0" />
              {t('messaging.chat.closed')}
            </p>
          </Alert>
        )}
      </div>
    </Card>
  );
}

/**
 * One message. The other person's can be reported (M3-4 with M3-6): the form opens under it, and an admin sees the
 * message with the few before it. A message an admin removed shows only that it was removed.
 */
function Bubble({
  message,
  otherName,
  reporting,
  onReport,
}: {
  message: Message;
  otherName: string;
  reporting: boolean;
  onReport: (open: boolean) => void;
}) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const reportable = !message.mine && !message.removed;
  return (
    <li className={`flex flex-col gap-1 ${message.mine ? 'items-end' : 'items-start'}`}>
      <div
        className={`max-w-[85%] rounded-2xl px-4 py-2 ${
          message.removed
            ? 'border border-dashed border-line bg-white text-muted'
            : message.mine
              ? 'rounded-br-sm bg-brand text-white'
              : 'rounded-bl-sm border border-line bg-white text-ink'
        }`}
      >
        <span className="sr-only">{message.mine ? t('messaging.chat.mine') : otherName}: </span>
        {message.removed ? (
          <p className="flex items-center gap-1.5 italic">
            <Ban aria-hidden className="size-4 shrink-0" />
            {t('messaging.chat.removed')}
          </p>
        ) : (
          <p className="break-words whitespace-pre-wrap">{message.body}</p>
        )}
        {message.masked && !message.removed && (
          <p className="mt-1 flex items-center gap-1 text-xs opacity-90">
            <EyeOff aria-hidden className="size-3.5 shrink-0" />
            {t('messaging.chat.masked')}
          </p>
        )}
        <p className="mt-0.5 text-right text-xs">{formatWhen(message.at, language)}</p>
      </div>
      {reportable && !reporting && (
        <button
          type="button"
          onClick={() => onReport(true)}
          aria-label={t('messaging.chat.reportThis', { name: otherName })}
          className="focus-ring inline-flex min-h-touch items-center gap-1 rounded px-1 text-xs font-semibold text-muted hover:text-danger"
        >
          <Flag aria-hidden className="size-3.5" />
          {t('messaging.chat.report')}
        </button>
      )}
      {reportable && reporting && (
        <div className="w-full max-w-md">
          <ReportForm
            subjectType="MESSAGE"
            subjectId={message.id}
            headingLevel={3}
            title={t('messaging.chat.reportTitle')}
            thanks={t('messaging.chat.reportThanks')}
            privacy={t('messaging.chat.reportPrivacy')}
            onCancel={() => onReport(false)}
          />
        </div>
      )}
    </li>
  );
}

function Composer({ id }: { id: string }) {
  const { t, i18n } = useTranslation();
  const language = i18n.resolvedLanguage ?? 'bn';
  const send = useSendMessage(id);
  const [text, setText] = useState('');
  const fieldId = useId();
  const left = MAX_MESSAGE_LENGTH - text.length;

  function submit() {
    const body = text.trim();
    if (!body || send.isPending) return;
    send.mutate(body, { onSuccess: () => setText('') });
  }

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    submit();
  }

  // Enter sends; Shift + Enter is a new line. Not while a Bangla keyboard (IME) is still composing a letter.
  function onKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault();
      submit();
    }
  }

  return (
    <form onSubmit={onSubmit} className="space-y-2">
      <label htmlFor={fieldId} className="sr-only">
        {t('messaging.chat.write')}
      </label>
      <div className="flex items-end gap-2">
        <textarea
          id={fieldId}
          rows={2}
          maxLength={MAX_MESSAGE_LENGTH}
          value={text}
          placeholder={t('messaging.chat.write')}
          onChange={(event) => setText(event.target.value)}
          onKeyDown={onKeyDown}
          className="control focus-ring flex-1 resize-y border-field"
        />
        <Button type="submit" loading={send.isPending} disabled={text.trim() === ''} className="shrink-0">
          <Send aria-hidden className="size-4" />
          {t('messaging.chat.send')}
        </Button>
      </div>
      <p className="flex flex-wrap justify-between gap-2 text-xs text-muted">
        <span>{t('messaging.chat.enterHint')}</span>
        {left <= 100 && <span>{t('messaging.chat.left', { number: formatNumber(left, language) })}</span>}
      </p>
      <ErrorAlert error={send.error} />
    </form>
  );
}
