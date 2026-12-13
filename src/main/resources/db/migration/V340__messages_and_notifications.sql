-- Feature M3-4 · Messages and notifications (Member-2, Shafin)
-- Chat between an employer and a job seeker they shortlisted, with phone numbers and other contacts hidden, and in-app
-- notifications (new messages, application updates, new matching jobs from M3-1, a post removed as a scam, a document
-- about to expire, the employer's verification result). Numbered V340, in M3-4's range; it references M2-2's
-- job_application (V250), so it runs after it on a new database. Every table goes with the account, post or application
-- (ON DELETE CASCADE), so deleting an account needs no listener.
--   * conversation: one per application, made when the employer shortlists it (or when either side first opens it).
--     *_read_at: when each side last read it; messages after that are unread for them.
--   * message.body: stored with phone numbers, e-mail addresses and chat-app names already replaced by "…" (masked);
--     the original text is never stored.
--   * notification: what happened, as a type and its values (params), so the web app writes it in the reader's
--     language. group_key keeps one unread notification per conversation (or post, or application): a new message
--     updates it.
CREATE TABLE conversation (
  id                uuid PRIMARY KEY DEFAULT uuidv7(),
  application_id    uuid NOT NULL UNIQUE REFERENCES job_application (id) ON DELETE CASCADE,
  job_id            uuid NOT NULL REFERENCES job (id) ON DELETE CASCADE,
  employer_user_id  uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  seeker_user_id    uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  created_at        timestamptz NOT NULL DEFAULT now(),
  last_message_at   timestamptz,
  employer_read_at  timestamptz,
  seeker_read_at    timestamptz,
  CHECK (employer_user_id <> seeker_user_id)
);
CREATE INDEX conversation_employer_idx ON conversation (employer_user_id, last_message_at DESC NULLS LAST);
CREATE INDEX conversation_seeker_idx ON conversation (seeker_user_id, last_message_at DESC NULLS LAST);

CREATE TABLE message (
  id               uuid PRIMARY KEY DEFAULT uuidv7(),
  conversation_id  uuid NOT NULL REFERENCES conversation (id) ON DELETE CASCADE,
  sender_user_id   uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  body             text NOT NULL CHECK (length(body) BETWEEN 1 AND 1000),
  masked           boolean NOT NULL DEFAULT false,   -- a phone number, e-mail address or chat-app name was hidden
  created_at       timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX message_conversation_idx ON message (conversation_id, created_at, id);

CREATE TABLE notification (
  id          uuid PRIMARY KEY DEFAULT uuidv7(),
  user_id     uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
  type        text NOT NULL CHECK (type IN ('MESSAGE', 'APPLICATION_RECEIVED', 'APPLICATION_WITHDRAWN',
                                            'APPLICATION_STATUS', 'JOB_MATCH', 'JOB_REMOVED', 'DOCUMENT_EXPIRING',
                                            'EMPLOYER_VERIFIED', 'EMPLOYER_REJECTED')),
  params      jsonb NOT NULL DEFAULT '{}',
  link        text CHECK (link LIKE '/%'),          -- a page of the web app
  group_key   text,
  read_at     timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX notification_user_idx ON notification (user_id, updated_at DESC, id DESC);
CREATE UNIQUE INDEX notification_unread_group_idx ON notification (user_id, group_key)
  WHERE read_at IS NULL AND group_key IS NOT NULL;
