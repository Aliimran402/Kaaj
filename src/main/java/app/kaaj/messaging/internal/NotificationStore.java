package app.kaaj.messaging.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Model (data access): notifications (table {@code notification}, V340). */
@Repository
class NotificationStore {

    /** What happened. The web app writes the sentence from the type and the params, in the reader's language. */
    enum Type {
        MESSAGE, APPLICATION_RECEIVED, APPLICATION_WITHDRAWN, APPLICATION_STATUS, JOB_MATCH, JOB_REMOVED, DOCUMENT_EXPIRING,
        EMPLOYER_VERIFIED, EMPLOYER_REJECTED
    }

    record Notification(UUID id, Type type, Map<String, Object> params, String link, Instant readAt, Instant createdAt,
                        Instant updatedAt) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

    private final JdbcClient jdbc;

    NotificationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A new notification. */
    void add(UUID userId, Type type, Map<String, ?> params, String link) {
        jdbc.sql("""
                        INSERT INTO notification (user_id, type, params, link)
                        VALUES (:user, :type, CAST(:params AS jsonb), :link)""")
                .param("user", userId).param("type", type.name()).param("params", JSON.writeValueAsString(params))
                .param("link", link).update();
    }

    /**
     * One unread notification per group: while the last one about the same thing (a conversation, a post's applicants)
     * is unread, it is updated (newer values, {@code count} + 1, newest again) instead of adding another.
     */
    void addOrBump(UUID userId, Type type, Map<String, ?> params, String link, String groupKey) {
        jdbc.sql("""
                        INSERT INTO notification (user_id, type, params, link, group_key)
                        VALUES (:user, :type, CAST(:params AS jsonb), :link, :group)
                        ON CONFLICT (user_id, group_key) WHERE read_at IS NULL AND group_key IS NOT NULL
                        DO UPDATE SET params = jsonb_set(EXCLUDED.params, '{count}',
                                          to_jsonb(COALESCE((notification.params->>'count')::int, 1) + 1)),
                                      link = EXCLUDED.link, updated_at = now()""")
                .param("user", userId).param("type", type.name()).param("params", JSON.writeValueAsString(params))
                .param("link", link).param("group", groupKey).update();
    }

    /** Only once per person and group, read or not (a post that goes live again doesn't notify twice). */
    boolean addOnce(UUID userId, Type type, Map<String, ?> params, String link, String groupKey) {
        return jdbc.sql("""
                        INSERT INTO notification (user_id, type, params, link, group_key)
                        SELECT :user, :type, CAST(:params AS jsonb), :link, :group
                        WHERE NOT EXISTS (SELECT 1 FROM notification WHERE user_id = :user AND group_key = :group)""")
                .param("user", userId).param("type", type.name()).param("params", JSON.writeValueAsString(params))
                .param("link", link).param("group", groupKey).update() > 0;
    }

    /** The newest first, after a point (updated_at, id) or from the start. */
    List<Notification> page(UUID userId, Instant beforeAt, UUID beforeId, int limit) {
        String after = beforeAt == null ? "" : " AND (updated_at < :at OR (updated_at = :at AND id < :id))";
        JdbcClient.StatementSpec sql = jdbc.sql("""
                        SELECT id, type, params::text AS params, link, read_at, created_at, updated_at FROM notification
                        WHERE user_id = :user""" + after + " ORDER BY updated_at DESC, id DESC LIMIT :limit")
                .param("user", userId).param("limit", limit);
        if (beforeAt != null) sql = sql.param("at", Timestamp.from(beforeAt)).param("id", beforeId);
        return sql.query((rs, row) -> new Notification(rs.getObject("id", UUID.class), Type.valueOf(rs.getString("type")),
                        JSON.readValue(rs.getString("params"), MAP), rs.getString("link"), instant(rs.getTimestamp("read_at")),
                        instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("updated_at"))))
                .list();
    }

    int unread(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM notification WHERE user_id = :user AND read_at IS NULL")
                .param("user", userId).query(Integer.class).single();
    }

    /** @return whether it was the person's (and unread) */
    boolean markRead(UUID userId, UUID id) {
        return jdbc.sql("UPDATE notification SET read_at = now() WHERE id = :id AND user_id = :user AND read_at IS NULL")
                .param("id", id).param("user", userId).update() > 0;
    }

    int markAllRead(UUID userId) {
        return jdbc.sql("UPDATE notification SET read_at = now() WHERE user_id = :user AND read_at IS NULL")
                .param("user", userId).update();
    }

    /** The unread message notification of one conversation is read once the conversation is opened. */
    void markGroupRead(UUID userId, String groupKey) {
        jdbc.sql("UPDATE notification SET read_at = now() WHERE user_id = :user AND group_key = :group AND read_at IS NULL")
                .param("user", userId).param("group", groupKey).update();
    }

    /** Deletes the notifications read before this time; unread ones stay. Returns how many went. */
    int deleteReadBefore(Instant cutoff) {
        return jdbc.sql("DELETE FROM notification WHERE read_at < :cutoff")
                .param("cutoff", Timestamp.from(cutoff)).update();
    }

    boolean exists(UUID userId, UUID id) {
        return jdbc.sql("SELECT count(*) FROM notification WHERE id = :id AND user_id = :user")
                .param("id", id).param("user", userId).query(Integer.class).single() > 0;
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
