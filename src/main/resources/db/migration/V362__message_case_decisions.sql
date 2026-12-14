-- M3-6 moderation of chat messages, continued: the decisions on a reported message (V361 added message.removed_at).
-- An admin removes the message (REMOVE_MESSAGE), also suspends its sender (SUSPEND_SENDER), both with status REMOVED,
-- or dismisses the case (DISMISS). V362: it changes M3-6's trust_case (V360), in M3-6's range.
ALTER TABLE trust_case DROP CONSTRAINT trust_case_decision_check;
ALTER TABLE trust_case ADD CONSTRAINT trust_case_decision_check
  CHECK (decision IN ('REMOVE_POST', 'SUSPEND_EMPLOYER', 'REMOVE_MESSAGE', 'SUSPEND_SENDER', 'DISMISS'));
