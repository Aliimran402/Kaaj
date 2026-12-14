package app.kaaj.messaging.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Model (data access): conversations and their messages (tables {@code conversation}, {@code message}, V340). */
@Repository
class ConversationStore {

    /** A conversation and its two people (user ids). */
    record Conversation(UUID id, UUID applicationId, UUID jobId, UUID employerUserId, UUID seekerUserId,
                        Instant createdAt, Instant lastMessageAt) {

        boolean has(UUID userId) {
            return employerUserId.equals(userId) || seekerUserId.equals(userId);
        }

        UUID other(UUID userId) {
            return employerUserId.equals(userId) ? seekerUserId : employerUserId;
        }
    }

    /** A conversation in someone's list: its last message and how many messages they haven't read. */
    record Listed(Conversation conversation, String lastBody, UUID lastSender, Instant lastAt, int unread) {}

    /** {@code removed}: an admin removed it after a report (M3-6); the people see "removed by Kaaj", not the text. */
    record Message(UUID id, UUID conversationId, UUID senderUserId, String body, boolean masked, Instant createdAt,
                   boolean removed) {}

    private static final String MESSAGE_COLUMNS =
            "id, conversation_id, sender_user_id, body, masked, created_at, removed_at IS NOT NULL AS removed";

    private static final String COLUMNS = """
            c.id, c.application_id, c.job_id, c.employer_user_id, c.seeker_user_id, c.created_at, c.last_message_at""";

    private final JdbcClient jdbc;

    ConversationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Conversation> find(UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM conversation c WHERE c.id = :id").param("id", id)
                .query(ConversationStore::conversation).optional();
    }

    Optional<Conversation> findByApplication(UUID applicationId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM conversation c WHERE c.application_id = :id").param("id", applicationId)
                .query(ConversationStore::conversation).optional();
    }

    /** The application's conversation, made now if there is none (two people opening it at once get the same one). */
    Conversation open(UUID applicationId, UUID jobId, UUID employerUserId, UUID seekerUserId) {
        jdbc.sql("""
                        INSERT INTO conversation (application_id, job_id, employer_user_id, seeker_user_id)
                        VALUES (:application, :job, :employer, :seeker)
                        ON CONFLICT (application_id) DO NOTHING""")
                .param("application", applicationId).param("job", jobId)
                .param("employer", employerUserId).param("seeker", seekerUserId).update();
        return findByApplication(applicationId).orElseThrow();
    }

    /** The person's conversations, the latest message first (at most 100), with what they haven't read. */
    List<Listed> listFor(UUID userId) {
        return jdbc.sql("SELECT " + COLUMNS + """
                        , m.body, m.sender_user_id, m.created_at AS last_at,
                          (SELECT count(*) FROM message u
                            WHERE u.conversation_id = c.id AND u.sender_user_id <> :me
                              AND u.created_at > COALESCE(CASE WHEN c.employer_user_id = :me THEN c.employer_read_at
                                                               ELSE c.seeker_read_at END, '-infinity')) AS unread
                        FROM conversation c
                        LEFT JOIN LATERAL (SELECT body, sender_user_id, created_at FROM message
                                           WHERE conversation_id = c.id AND removed_at IS NULL
                                           ORDER BY created_at DESC, id DESC LIMIT 1) m ON true
                        WHERE c.employer_user_id = :me OR c.seeker_user_id = :me
                        ORDER BY COALESCE(c.last_message_at, c.created_at) DESC
                        LIMIT 100""")
                .param("me", userId)
                .query((rs, row) -> new Listed(conversation(rs, row), rs.getString("body"),
                        rs.getObject("sender_user_id", UUID.class), instant(rs.getTimestamp("last_at")),
                        rs.getInt("unread")))
                .list();
    }

    /** Messages before a point (or the latest), newest first; {@code limit} of them. */
    List<Message> messages(UUID conversationId, Instant beforeAt, UUID beforeId, int limit) {
        String after = beforeAt == null ? "" : " AND (created_at < :at OR (created_at = :at AND id < :id))";
        JdbcClient.StatementSpec sql = jdbc.sql("SELECT " + MESSAGE_COLUMNS + """
                         FROM message
                        WHERE conversation_id = :conversation""" + after + " ORDER BY created_at DESC, id DESC LIMIT :limit")
                .param("conversation", conversationId).param("limit", limit);
        if (beforeAt != null) sql = sql.param("at", Timestamp.from(beforeAt)).param("id", beforeId);
        return sql.query(ConversationStore::message).list();
    }

    Message addMessage(UUID conversationId, UUID senderUserId, String body, boolean masked, Instant now) {
        Message message = jdbc.sql("""
                        INSERT INTO message (conversation_id, sender_user_id, body, masked, created_at)
                        VALUES (:conversation, :sender, :body, :masked, :now)
                        RETURNING id, conversation_id, sender_user_id, body, masked, created_at, false AS removed""")
                .param("conversation", conversationId).param("sender", senderUserId).param("body", body)
                .param("masked", masked).param("now", Timestamp.from(now))
                .query(ConversationStore::message).single();
        jdbc.sql("UPDATE conversation SET last_message_at = :now WHERE id = :id")
                .param("now", Timestamp.from(now)).param("id", conversationId).update();
        return message;
    }

    Optional<Message> findMessage(UUID messageId) {
        return jdbc.sql("SELECT " + MESSAGE_COLUMNS + " FROM message WHERE id = :id").param("id", messageId)
                .query(ConversationStore::message).optional();
    }

    /** An admin removed the message (M3-6); false if it was already removed or doesn't exist. */
    boolean removeMessage(UUID messageId, Instant now) {
        return jdbc.sql("UPDATE message SET removed_at = :now WHERE id = :id AND removed_at IS NULL")
                .param("now", Timestamp.from(now)).param("id", messageId).update() > 0;
    }

    /** The ids of every message in the conversations this person takes part in, sent or received. */
    List<UUID> messageIdsInConversationsOf(UUID userId) {
        return jdbc.sql("""
                        SELECT m.id FROM message m JOIN conversation c ON c.id = m.conversation_id
                        WHERE c.employer_user_id = :me OR c.seeker_user_id = :me""")
                .param("me", userId).query(UUID.class).list();
    }

    /** Everything up to now is read for this person. */
    void markRead(Conversation conversation, UUID userId, Instant now) {
        String column = conversation.employerUserId().equals(userId) ? "employer_read_at" : "seeker_read_at";
        jdbc.sql("UPDATE conversation SET " + column + " = :now WHERE id = :id")
                .param("now", Timestamp.from(now)).param("id", conversation.id()).update();
    }

    /** This person's conversations with a message they haven't read yet, for the header badge. */
    int unreadFor(UUID userId) {
        return jdbc.sql("""
                        SELECT count(DISTINCT c.id) FROM message m JOIN conversation c ON c.id = m.conversation_id
                        WHERE (c.employer_user_id = :me OR c.seeker_user_id = :me) AND m.sender_user_id <> :me
                          AND m.created_at > COALESCE(CASE WHEN c.employer_user_id = :me THEN c.employer_read_at
                                                           ELSE c.seeker_read_at END, '-infinity')""")
                .param("me", userId).query(Integer.class).single();
    }

    private static Conversation conversation(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Conversation(rs.getObject("id", UUID.class), rs.getObject("application_id", UUID.class),
                rs.getObject("job_id", UUID.class), rs.getObject("employer_user_id", UUID.class),
                rs.getObject("seeker_user_id", UUID.class), instant(rs.getTimestamp("created_at")),
                instant(rs.getTimestamp("last_message_at")));
    }

    private static Message message(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Message(rs.getObject("id", UUID.class), rs.getObject("conversation_id", UUID.class),
                rs.getObject("sender_user_id", UUID.class), rs.getString("body"), rs.getBoolean("masked"),
                instant(rs.getTimestamp("created_at")), rs.getBoolean("removed"));
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
