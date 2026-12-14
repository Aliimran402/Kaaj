package app.kaaj.trust.internal;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.UUID;

import app.kaaj.employer.EmployerDirectory;
import app.kaaj.employer.EmployerSummary;
import app.kaaj.identity.AuditLog;
import app.kaaj.identity.UserAdmin;
import app.kaaj.identity.UserDirectory;
import app.kaaj.job.Finding;
import app.kaaj.job.JobContent;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobModeration;
import app.kaaj.job.JobRuleChecks;
import app.kaaj.job.JobStatus;
import app.kaaj.job.JobSummary;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.CursorPage;
import app.kaaj.trust.JobRemovedAsScam;
import app.kaaj.trust.MessageModeration;
import app.kaaj.trust.MessageModeration.ReportedMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: users' reports, the admin queue and the admins' decisions, each with an audit entry (M3-6). Reports are about
 * job posts or, from the other person in a chat, about a chat message (M3-4); both kinds share the queue.
 */
@Service
@Transactional
class TrustService {

    static final Set<String> REASONS = Set.of("ASKED_FOR_MONEY", "FAKE_JOB", "HARASSMENT", "OTHER");
    static final List<String> STATUSES = List.of("OPEN", "REMOVED", "DISMISSED");
    static final Set<String> JOB_DECISIONS = Set.of("REMOVE_POST", "SUSPEND_EMPLOYER", "DISMISS");
    static final Set<String> MESSAGE_DECISIONS = Set.of("REMOVE_MESSAGE", "SUSPEND_SENDER", "DISMISS");
    /** How many earlier messages of the chat the moderator sees with a reported one. */
    static final int MESSAGE_CONTEXT = 5;
    private static final int PREVIEW = 120;
    static final int MAX_TEXT = 500;
    private static final int PAGE = 20;
    private static final int MAX_OFFSET = 10_000;

    private final CaseStore cases;
    private final JobModeration moderation;
    private final MessageModeration messages;
    private final JobDirectory jobs;
    private final EmployerDirectory employers;
    private final UserDirectory users;
    private final UserAdmin userAdmin;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final int reportsToHold;
    private final int reportsPerDay;

    TrustService(CaseStore cases, JobModeration moderation, MessageModeration messages, JobDirectory jobs,
                 EmployerDirectory employers, UserDirectory users, UserAdmin userAdmin, AuditLog audit,
                 ApplicationEventPublisher events,
                 @Value("${kaaj.trust.reports-to-hold:3}") int reportsToHold,
                 @Value("${kaaj.trust.reports-per-day:10}") int reportsPerDay) {
        this.cases = cases;
        this.moderation = moderation;
        this.messages = messages;
        this.jobs = jobs;
        this.employers = employers;
        this.users = users;
        this.userAdmin = userAdmin;
        this.audit = audit;
        this.events = events;
        this.reportsToHold = reportsToHold;
        this.reportsPerDay = reportsPerDay;
    }

    // ---------------------------------------------------------------- reports

    /**
     * A signed-in user reports a live (or paused) post that isn't their own. One report per person per post; at most
     * {@code kaaj.trust.reports-per-day} a day. The post joins the admin queue (one open case per post, new reports join
     * it); after {@code kaaj.trust.reports-to-hold} reports it leaves search until an admin decides.
     */
    void report(UUID reporterId, TrustViews.ReportRequest request) {
        if (request == null || request.subjectId() == null) throw ApiException.badRequest("report.subject-required");
        String type = request.subjectType() == null ? CaseStore.JOB : request.subjectType();
        if (!CaseStore.JOB.equals(type) && !CaseStore.MESSAGE.equals(type)) {
            throw ApiException.badRequest("report.subject-unsupported");
        }
        if (request.reason() == null || !REASONS.contains(request.reason())) {
            throw ApiException.badRequest("report.reason.required");
        }
        String details = request.details() == null || request.details().isBlank() ? null : request.details().strip();
        if (details != null && details.length() > MAX_TEXT) throw ApiException.badRequest("report.details.length", MAX_TEXT);
        if (CaseStore.MESSAGE.equals(type)) {
            reportMessage(reporterId, request.subjectId(), request.reason(), details);
            return;
        }

        JobContent post = moderation.content(request.subjectId())
                .filter(p -> p.status() == JobStatus.PUBLISHED || p.status() == JobStatus.PAUSED)
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
        boolean ownPost = employers.findByOwner(reporterId)
                .filter(employer -> employer.id().equals(post.employerId())).isPresent();
        if (ownPost) throw ApiException.badRequest("report.own-post");
        if (cases.hasReported(reporterId, type, post.id())) throw ApiException.conflict("report.duplicate");
        if (cases.reportsInLastDay(reporterId) >= reportsPerDay) throw ApiException.tooMany("report.limit", reportsPerDay);

        UUID caseId = cases.lockOpen(type, post.id()).map(CaseStore.CaseRow::id)
                .orElseGet(() -> cases.openOrUpdate(type, post.id(), "REPORT", JobRuleChecks.check(post), null, null));
        if (!cases.addReport(caseId, reporterId, type, post.id(), request.reason(), details)) {
            throw ApiException.conflict("report.duplicate");   // the same person, twice at once
        }
        if (cases.countReport(caseId) >= reportsToHold) moderation.hold(post.id(), JobModeration.REPORTED);
    }

    /**
     * The other person in a chat reports a message they received (M3-4). Only the two people of the conversation can
     * reach it (anyone else gets 404, as for the chat itself), and not one's own message. A chat has only two people, so
     * the first report opens a case at once; the message stays visible until an admin decides. Same daily limit and
     * one report per person and message as for posts.
     */
    private void reportMessage(UUID reporterId, UUID messageId, String reason, String details) {
        ReportedMessage message = messages.find(messageId)
                .filter(m -> m.senderUserId().equals(reporterId) || m.recipientUserId().equals(reporterId))
                .orElseThrow(() -> ApiException.notFound("message.not-found"));
        if (message.senderUserId().equals(reporterId)) throw ApiException.badRequest("report.own-message");
        if (message.removed()) throw ApiException.conflict("report.message-removed");
        if (cases.hasReported(reporterId, CaseStore.MESSAGE, messageId)) throw ApiException.conflict("report.message-duplicate");
        if (cases.reportsInLastDay(reporterId) >= reportsPerDay) throw ApiException.tooMany("report.limit", reportsPerDay);

        UUID caseId = cases.lockOpen(CaseStore.MESSAGE, messageId).map(CaseStore.CaseRow::id)
                .orElseGet(() -> cases.openOrUpdate(CaseStore.MESSAGE, messageId, "REPORT",
                        JobRuleChecks.checkText(message.body()), null, null));
        if (!cases.addReport(caseId, reporterId, CaseStore.MESSAGE, messageId, reason, details)) {
            throw ApiException.conflict("report.message-duplicate");
        }
        cases.countReport(caseId);
    }

    // ---------------------------------------------------------------- the admin queue

    @Transactional(readOnly = true)
    CursorPage<TrustViews.CaseSummary> list(String status, String cursor) {
        String wanted = status == null || status.isBlank() ? "OPEN" : status;
        if (!STATUSES.contains(wanted)) throw ApiException.badRequest("case.status.unknown");
        int offset = decode(cursor);
        List<CaseStore.CaseRow> rows = cases.list(wanted, offset, PAGE + 1);
        boolean more = rows.size() > PAGE;
        List<CaseStore.CaseRow> page = rows.stream().limit(PAGE).toList();
        Map<UUID, JobSummary> posts = jobs.findAllById(page.stream()
                .filter(row -> CaseStore.JOB.equals(row.subjectType())).map(CaseStore.CaseRow::subjectId).toList());
        Map<UUID, ReportedMessage> reported = page.stream()
                .filter(row -> CaseStore.MESSAGE.equals(row.subjectType()))
                .map(row -> messages.find(row.subjectId()))
                .flatMap(Optional::stream)
                .collect(Collectors.toMap(ReportedMessage::id, Function.identity()));
        Map<UUID, JobSummary> chats = jobs.findAllById(reported.values().stream().map(ReportedMessage::jobId).toList());
        List<TrustViews.CaseSummary> items = page.stream().map(row -> {
            if (!CaseStore.MESSAGE.equals(row.subjectType())) return summary(row, posts.get(row.subjectId()), null);
            ReportedMessage message = reported.get(row.subjectId());
            return summary(row, message == null ? null : chats.get(message.jobId()), message);
        }).toList();
        return new CursorPage<>(items, more && offset + PAGE <= MAX_OFFSET ? encode(offset + PAGE) : null);
    }

    @Transactional(readOnly = true)
    Map<String, Long> counts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String status : STATUSES) counts.put(status, cases.count(status));
        return counts;
    }

    @Transactional(readOnly = true)
    TrustViews.CaseDetail detail(UUID caseId) {
        return detail(cases.find(caseId).orElseThrow(() -> ApiException.notFound("case.not-found")));
    }

    /**
     * {@code REMOVE_POST} blocks the post and warns its applicants ({@link JobRemovedAsScam}); {@code SUSPEND_EMPLOYER}
     * also suspends the employer's account; {@code DISMISS} puts a post that screening or reports held back online. Each
     * needs a note and writes an audit entry.
     */
    TrustViews.CaseDetail decide(UUID caseId, UUID adminId, TrustViews.DecisionRequest request) {
        String decision = request == null ? null : request.decision();
        String note = request == null || request.note() == null ? "" : request.note().strip();
        if (decision == null || !(JOB_DECISIONS.contains(decision) || MESSAGE_DECISIONS.contains(decision))) {
            throw ApiException.badRequest("case.decision.required");
        }
        if (note.length() < 3) throw ApiException.badRequest("case.note.required");
        if (note.length() > MAX_TEXT) throw ApiException.badRequest("case.note.length", MAX_TEXT);

        CaseStore.CaseRow row = cases.lock(caseId).orElseThrow(() -> ApiException.notFound("case.not-found"));
        if (!"OPEN".equals(row.status())) throw ApiException.conflict("case.closed");
        if (CaseStore.MESSAGE.equals(row.subjectType())) return decideMessage(row, adminId, decision, note);
        if (!JOB_DECISIONS.contains(decision)) throw ApiException.badRequest("case.decision.required");
        JobContent post = moderation.content(row.subjectId()).orElseThrow(() -> ApiException.notFound("job.not-found"));
        String target = "job:" + post.id();
        Map<String, String> details = Map.of("case", caseId.toString(), "note", note);
        switch (decision) {
            case "REMOVE_POST", "SUSPEND_EMPLOYER" -> {
                moderation.block(post.id(), JobModeration.REMOVED);
                audit.record(adminId, "JOB_REMOVED", target, details);
                if ("SUSPEND_EMPLOYER".equals(decision)) {
                    EmployerSummary employer = employers.findById(post.employerId())
                            .orElseThrow(() -> ApiException.notFound("employer.not-found"));
                    userAdmin.suspend(employer.ownerId(), adminId, note);
                }
                events.publishEvent(new JobRemovedAsScam(post.id(), post.employerId()));
            }
            default -> {
                if (post.status() == JobStatus.IN_REVIEW) moderation.publish(post.id());
                else if (post.status() == JobStatus.BLOCKED && JobModeration.SCREENING_BLOCKED.equals(post.statusReason())) {
                    moderation.restore(post.id());
                }
                audit.record(adminId, "CASE_DISMISSED", target, details);
            }
        }
        if (!cases.decide(caseId, "DISMISS".equals(decision) ? "DISMISSED" : "REMOVED", decision, note, adminId)) {
            throw ApiException.conflict("case.closed");
        }
        return detail(caseId);
    }

    /**
     * A reported chat message: {@code REMOVE_MESSAGE} hides it from both people ("removed by Kaaj");
     * {@code SUSPEND_SENDER} also suspends the sender's account (an employer's posts then go offline too);
     * {@code DISMISS} leaves it. A message that no longer exists (its chat went with an account) can still be removed or
     * dismissed, which closes the case, but its sender can't be found to suspend.
     */
    private TrustViews.CaseDetail decideMessage(CaseStore.CaseRow row, UUID adminId, String decision, String note) {
        if (!MESSAGE_DECISIONS.contains(decision)) throw ApiException.badRequest("case.decision.required");
        Optional<ReportedMessage> message = messages.find(row.subjectId());
        String target = "message:" + row.subjectId();
        Map<String, String> details = Map.of("case", row.id().toString(), "note", note);
        if ("DISMISS".equals(decision)) {
            audit.record(adminId, "CASE_DISMISSED", target, details);
        } else {
            if ("SUSPEND_SENDER".equals(decision) && message.isEmpty()) {
                throw ApiException.notFound("message.not-found");
            }
            messages.remove(row.subjectId());
            audit.record(adminId, "MESSAGE_REMOVED", target, details);
            if ("SUSPEND_SENDER".equals(decision)) userAdmin.suspend(message.get().senderUserId(), adminId, note);
        }
        if (!cases.decide(row.id(), "DISMISS".equals(decision) ? "DISMISSED" : "REMOVED", decision, note, adminId)) {
            throw ApiException.conflict("case.closed");
        }
        return detail(row.id());
    }

    // ---------------------------------------------------------------- the employer's own post

    /** Why the employer's post is in review or blocked: the newest case's findings and, once removed, the admin's note. */
    @Transactional(readOnly = true)
    TrustViews.ScreeningView screening(UUID ownerUserId, UUID jobId) {
        EmployerSummary employer = employers.findByOwner(ownerUserId)
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
        JobContent post = moderation.content(jobId)
                .filter(p -> p.employerId().equals(employer.id()))
                .orElseThrow(() -> ApiException.notFound("job.not-found"));
        return cases.findLatest(CaseStore.JOB, post.id())
                .map(row -> new TrustViews.ScreeningView(row.status(), row.screening(), row.findings(), row.decision(),
                        "REMOVED".equals(row.status()) ? row.note() : null, row.reportCount() > 0))
                .orElseGet(() -> new TrustViews.ScreeningView(null, null, JobRuleChecks.check(post), null, null, false));
    }

    // ---------------------------------------------------------------- helpers

    private TrustViews.CaseDetail detail(CaseStore.CaseRow row) {
        if (CaseStore.MESSAGE.equals(row.subjectType())) return messageDetail(row);
        JobContent post = moderation.content(row.subjectId()).orElse(null);
        EmployerSummary employer = post == null ? null : employers.findById(post.employerId()).orElse(null);
        String ownerEmail = employer == null ? null : users.emailsOf(List.of(employer.ownerId())).get(employer.ownerId());
        return new TrustViews.CaseDetail(row.id(), row.subjectType(), row.subjectId(), row.source(), row.screening(),
                row.reportCount(), row.status(), row.decision(), row.note(), row.createdAt(), row.decidedAt(),
                row.findings(), row.aiAssessment(),
                post == null ? null : new TrustViews.JobBrief(post.id(), post.titleBn(), post.titleEn(),
                        post.descriptionBn(), post.descriptionEn(), post.wageMin(), post.wageMax(), post.wagePeriod(),
                        post.hours(), post.areaName(), post.status(), post.statusReason()),
                employer == null ? null : new TrustViews.EmployerBrief(employer.id(), employer.name(),
                        employer.verified(), ownerEmail, userAdmin.isActive(employer.ownerId())),
                reports(row), null);
    }

    /** A reported chat message: the message, its sender and receiver, the messages before it, and the job it is about. */
    private TrustViews.CaseDetail messageDetail(CaseStore.CaseRow row) {
        ReportedMessage message = messages.find(row.subjectId()).orElse(null);
        TrustViews.MessageBrief brief = null;
        if (message != null) {
            JobSummary job = jobs.findById(message.jobId()).orElse(null);
            UUID employerOwner = job == null ? null
                    : employers.findById(job.employerId()).map(EmployerSummary::ownerId).orElse(null);
            Map<UUID, String> emails = users.emailsOf(List.of(message.senderUserId(), message.recipientUserId()));
            List<TrustViews.ContextLine> before = messages.before(message.id(), MESSAGE_CONTEXT).stream()
                    .map(m -> new TrustViews.ContextLine(m.senderUserId().equals(message.senderUserId()),
                            m.removed() ? "" : m.body(), m.removed(), m.createdAt()))
                    .toList();
            brief = new TrustViews.MessageBrief(message.id(), message.body(), message.masked(), message.removed(),
                    message.createdAt(),
                    person(message.senderUserId(), emails, employerOwner),
                    person(message.recipientUserId(), emails, employerOwner),
                    job == null ? null : job.titleBn(), job == null ? null : job.titleEn(), before);
        }
        return new TrustViews.CaseDetail(row.id(), row.subjectType(), row.subjectId(), row.source(), row.screening(),
                row.reportCount(), row.status(), row.decision(), row.note(), row.createdAt(), row.decidedAt(),
                row.findings(), row.aiAssessment(), null, null, reports(row), brief);
    }

    private TrustViews.PersonBrief person(UUID userId, Map<UUID, String> emails, UUID employerOwner) {
        return new TrustViews.PersonBrief(userId, emails.get(userId), userId.equals(employerOwner) ? "EMPLOYER" : "SEEKER",
                userAdmin.isActive(userId));
    }

    private List<TrustViews.ReportView> reports(CaseStore.CaseRow row) {
        return cases.reports(row.subjectType(), row.subjectId()).stream()
                .map(report -> new TrustViews.ReportView(report.reason(), report.details(), report.createdAt()))
                .toList();
    }

    /** A row of the queue; for a message, {@code post} is the job its chat is about. */
    private static TrustViews.CaseSummary summary(CaseStore.CaseRow row, JobSummary post, ReportedMessage message) {
        String preview = message == null ? null : message.body().length() <= PREVIEW ? message.body()
                : message.body().substring(0, PREVIEW) + "…";
        return new TrustViews.CaseSummary(row.id(), row.subjectType(), row.subjectId(), row.source(), row.screening(),
                row.reportCount(), row.status(), row.decision(),
                post == null ? null : post.titleBn(), post == null ? null : post.titleEn(),
                post == null ? null : post.employerName(), post == null || message != null ? null : post.status(),
                row.findings().stream()
                        .filter(f -> f.kind() == Finding.Kind.BLOCK || f.kind() == Finding.Kind.REVIEW)
                        .map(Finding::code).distinct().toList(),
                row.createdAt(), row.decidedAt(), preview);
    }

    static String encode(int offset) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(("o" + offset).getBytes(StandardCharsets.UTF_8));
    }

    static int decode(String cursor) {
        if (cursor == null || cursor.isBlank()) return 0;
        try {
            String text = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            if (!text.startsWith("o")) throw ApiException.badRequest("error.bad-cursor");
            int offset = Integer.parseInt(text.substring(1));
            if (offset < 0 || offset > MAX_OFFSET) throw ApiException.badRequest("error.bad-cursor");
            return offset;
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("error.bad-cursor");
        }
    }
}
