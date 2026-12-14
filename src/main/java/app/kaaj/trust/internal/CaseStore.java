package app.kaaj.trust.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.job.Finding;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Model (data access): the {@code trust_case} and {@code report} tables (V360), with plain SQL. */
@Component
class CaseStore {

    static final String JOB = "JOB";
    static final String MESSAGE = "MESSAGE";

    /** One row of {@code trust_case}. */
    record CaseRow(
            UUID id, String subjectType, UUID subjectId, String source, List<Finding> findings,
            ScamAssessment aiAssessment, String screening, int reportCount, String status, String decision,
            String note, UUID decidedBy, Instant decidedAt, Instant createdAt, Instant updatedAt) {}

    /** One row of {@code report}. */
    record ReportRow(UUID id, UUID reporterId, String reason, String details, Instant createdAt) {}

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String COLUMNS = """
            id, subject_type, subject_id, source, findings::text AS findings, ai_assessment::text AS ai_assessment,
            screening, report_count, status, decision, note, decided_by, decided_at, created_at, updated_at""";

    private final JdbcClient jdbc;

    CaseStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- cases

    Optional<CaseRow> find(UUID caseId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM trust_case WHERE id = :id")
                .param("id", caseId)
                .query(CaseStore::caseRow)
                .optional();
    }

    /** The subject's open case, locked until the transaction ends, so two reports or decisions don't cross. */
    Optional<CaseRow> lockOpen(String subjectType, UUID subjectId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM trust_case"
                        + " WHERE subject_type = :type AND subject_id = :subject AND status = 'OPEN' FOR UPDATE")
                .param("type", subjectType)
                .param("subject", subjectId)
                .query(CaseStore::caseRow)
                .optional();
    }

    /** One case, locked until the transaction ends (an admin's decision). */
    Optional<CaseRow> lock(UUID caseId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM trust_case WHERE id = :id FOR UPDATE")
                .param("id", caseId)
                .query(CaseStore::caseRow)
                .optional();
    }

    /** The newest case about a subject (an open one first), for the employer's view of their post. */
    Optional<CaseRow> findLatest(String subjectType, UUID subjectId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM trust_case WHERE subject_type = :type AND subject_id = :subject"
                        + " ORDER BY (status = 'OPEN') DESC, created_at DESC LIMIT 1")
                .param("type", subjectType)
                .param("subject", subjectId)
                .query(CaseStore::caseRow)
                .optional();
    }

    /**
     * Opens a case, or updates the subject's open case: screening runs again after an edit, and its newest findings
     * replace the old ones. A case opened by reports that screening later flags keeps its source and gets the outcome.
     * Two transactions opening the first case at once are caught by the unique index; the second updates instead.
     */
    UUID openOrUpdate(String subjectType, UUID subjectId, String source, List<Finding> findings, ScamAssessment ai,
                      String screening) {
        Optional<UUID> updated = update(subjectType, subjectId, findings, ai, screening);
        if (updated.isPresent()) return updated.get();
        Optional<UUID> inserted = jdbc.sql("""
                        INSERT INTO trust_case (subject_type, subject_id, source, findings, ai_assessment, screening)
                        VALUES (:type, :subject, :source, CAST(:findings AS jsonb), CAST(:ai AS jsonb), :screening)
                        ON CONFLICT (subject_type, subject_id) WHERE status = 'OPEN' DO NOTHING
                        RETURNING id""")
                .param("type", subjectType)
                .param("subject", subjectId)
                .param("source", source)
                .param("findings", json(findings))
                .param("ai", ai == null ? null : json(ai))
                .param("screening", screening)
                .query(UUID.class)
                .optional();
        return inserted.orElseGet(() -> update(subjectType, subjectId, findings, ai, screening).orElseThrow());
    }

    private Optional<UUID> update(String subjectType, UUID subjectId, List<Finding> findings, ScamAssessment ai,
                                  String screening) {
        return jdbc.sql("""
                        UPDATE trust_case
                        SET findings = CAST(:findings AS jsonb),
                            ai_assessment = COALESCE(CAST(:ai AS jsonb), ai_assessment),
                            screening = COALESCE(:screening, screening),
                            updated_at = now()
                        WHERE subject_type = :type AND subject_id = :subject AND status = 'OPEN'
                        RETURNING id""")
                .param("findings", json(findings))
                .param("ai", ai == null ? null : json(ai))
                .param("screening", screening)
                .param("type", subjectType)
                .param("subject", subjectId)
                .query(UUID.class)
                .optional();
    }

    /**
     * Deletes every case about these subjects, open or decided, and the reports in them: their account was deleted.
     * Returns how many cases went.
     */
    int deleteAbout(String subjectType, Collection<UUID> subjectIds) {
        if (subjectIds.isEmpty()) return 0;
        return jdbc.sql("DELETE FROM trust_case WHERE subject_type = :type AND subject_id IN (:ids)")
                .param("type", subjectType)
                .param("ids", subjectIds)
                .update();
    }

    /**
     * Deletes one person's reports (their account was deleted) and takes them out of their cases' counts, so the queue,
     * which puts the most reported first, stays right.
     */
    void forgetReportsOf(UUID reporterId) {
        jdbc.sql("""
                        UPDATE trust_case c SET report_count = greatest(c.report_count - r.n, 0), updated_at = now()
                        FROM (SELECT case_id, count(*) AS n FROM report WHERE reporter_id = :reporter GROUP BY case_id) r
                        WHERE c.id = r.case_id""")
                .param("reporter", reporterId)
                .update();
        jdbc.sql("DELETE FROM report WHERE reporter_id = :reporter").param("reporter", reporterId).update();
    }

    /** Adds one report to the case's count and returns the new count. */
    int countReport(UUID caseId) {
        return jdbc.sql("UPDATE trust_case SET report_count = report_count + 1, updated_at = now() WHERE id = :id"
                        + " RETURNING report_count")
                .param("id", caseId)
                .query(Integer.class)
                .single();
    }

    /** Records the admin's decision; false if the case was no longer open. */
    boolean decide(UUID caseId, String status, String decision, String note, UUID adminId) {
        return jdbc.sql("""
                        UPDATE trust_case
                        SET status = :status, decision = :decision, note = :note, decided_by = :admin,
                            decided_at = now(), updated_at = now()
                        WHERE id = :id AND status = 'OPEN'""")
                .param("status", status)
                .param("decision", decision)
                .param("note", note)
                .param("admin", adminId)
                .param("id", caseId)
                .update() == 1;
    }

    /**
     * The queue: open cases with the most reports, then the oldest, first; decided cases newest first. Offset paging:
     * the order isn't by one column, so a key cursor doesn't fit, and the queue is short.
     */
    List<CaseRow> list(String status, int offset, int limit) {
        String order = "OPEN".equals(status) ? "report_count DESC, created_at ASC, id" : "decided_at DESC, id";
        return jdbc.sql("SELECT " + COLUMNS + " FROM trust_case WHERE status = :status ORDER BY " + order
                        + " LIMIT :limit OFFSET :offset")
                .param("status", status)
                .param("limit", limit)
                .param("offset", offset)
                .query(CaseStore::caseRow)
                .list();
    }

    long count(String status) {
        return jdbc.sql("SELECT count(*) FROM trust_case WHERE status = :status")
                .param("status", status)
                .query(Long.class)
                .single();
    }

    // ---------------------------------------------------------------- reports

    boolean hasReported(UUID reporterId, String subjectType, UUID subjectId) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM report
                                       WHERE reporter_id = :reporter AND subject_type = :type AND subject_id = :subject)""")
                .param("reporter", reporterId)
                .param("type", subjectType)
                .param("subject", subjectId)
                .query(Boolean.class)
                .single();
    }

    int reportsInLastDay(UUID reporterId) {
        return jdbc.sql("SELECT count(*) FROM report WHERE reporter_id = :reporter AND created_at > now() - interval '1 day'")
                .param("reporter", reporterId)
                .query(Integer.class)
                .single();
    }

    /** Saves a report; false if this person already reported the subject (the unique key). */
    boolean addReport(UUID caseId, UUID reporterId, String subjectType, UUID subjectId, String reason, String details) {
        return jdbc.sql("""
                        INSERT INTO report (case_id, reporter_id, subject_type, subject_id, reason, details)
                        VALUES (:case, :reporter, :type, :subject, :reason, :details)
                        ON CONFLICT (reporter_id, subject_type, subject_id) DO NOTHING""")
                .param("case", caseId)
                .param("reporter", reporterId)
                .param("type", subjectType)
                .param("subject", subjectId)
                .param("reason", reason)
                .param("details", details)
                .update() == 1;
    }

    /** Reports about a subject (all its cases), newest first. */
    List<ReportRow> reports(String subjectType, UUID subjectId) {
        return jdbc.sql("""
                        SELECT id, reporter_id, reason, details, created_at FROM report
                        WHERE subject_type = :type AND subject_id = :subject ORDER BY created_at DESC""")
                .param("type", subjectType)
                .param("subject", subjectId)
                .query((rs, row) -> new ReportRow(rs.getObject("id", UUID.class), rs.getObject("reporter_id", UUID.class),
                        rs.getString("reason"), rs.getString("details"), instant(rs, "created_at")))
                .list();
    }

    // ---------------------------------------------------------------- mapping

    private static CaseRow caseRow(ResultSet rs, int row) throws SQLException {
        String ai = rs.getString("ai_assessment");
        return new CaseRow(
                rs.getObject("id", UUID.class),
                rs.getString("subject_type"),
                rs.getObject("subject_id", UUID.class),
                rs.getString("source"),
                List.of(JSON.readValue(rs.getString("findings"), Finding[].class)),
                ai == null ? null : JSON.readValue(ai, ScamAssessment.class),
                rs.getString("screening"),
                rs.getInt("report_count"),
                rs.getString("status"),
                rs.getString("decision"),
                rs.getString("note"),
                rs.getObject("decided_by", UUID.class),
                instant(rs, "decided_at"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static String json(Object value) {
        return JSON.writeValueAsString(value);
    }
}
