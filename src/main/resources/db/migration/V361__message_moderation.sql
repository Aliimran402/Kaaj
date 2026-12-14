-- M3-6 moderation of chat messages (reported by the other person in the chat, decided in the admin's case queue).
-- V361, not V34x: it changes M3-4's message table (V340), and V36x is M3-6's range. trust_case and report already allow
-- subject_type 'MESSAGE' (V360).
--
-- removed_at: an admin removed the message. Both people then see "removed by Kaaj" instead of the text; the text stays
-- here for the case's record, and goes with the conversation like every other message.
ALTER TABLE message ADD COLUMN removed_at timestamptz;
