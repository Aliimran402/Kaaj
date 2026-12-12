package app.kaaj.trust.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import app.kaaj.job.Finding;
import app.kaaj.job.JobContent;
import app.kaaj.job.JobModeration;
import app.kaaj.job.JobRuleChecks;
import app.kaaj.job.JobStatus;
import app.kaaj.job.JobSubmitted;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Model: scam screening (M3-6). Every submitted post is checked before it goes live (context file §10.6):
 * <pre>
 *   any rule BLOCK (asks job seekers for money)                    → BLOCKED, case opened
 *   any rule REVIEW (contact details, easy money, abroad, no RL)   → IN_REVIEW (the admin queue), case opened
 *   rules pass, AI check off                                       → PUBLISHED (the rules alone)
 *   rules pass, AI says HIGH risk or a request for money           → IN_REVIEW, case opened
 *   rules pass, AI check tried and failed                          → kaaj.screening.when-ai-fails (REVIEW by default)
 *   rules pass, AI says LOW or MEDIUM                              → PUBLISHED
 * </pre>
 * Two steps, so the employer's submit is never slowed down by the AI and no database connection is held while it reads:
 * the rules run during the submit, in its transaction ({@link #onSubmitted}), so the answer already shows "Blocked",
 * "In review" or "Published". A post that passes the rules while the AI check is on waits as "Checking your post"
 * ({@link JobModeration#SCREENING}); after the commit, on another thread, the AI reads it and a short transaction saves
 * the decision ({@link #afterSubmit}). Events are kept in memory only, so {@link #sweep} picks up posts whose check
 * never ran or died half-way (a restart).
 * <p>
 * The model never publishes or blocks on its own: Java decides from the rules plus the assessment.
 */
@Component
class Screening {

    enum Decision { PUBLISH, REVIEW, BLOCK }

    private static final Logger log = LoggerFactory.getLogger(Screening.class);

    /** A post waiting this long for its AI check is picked up by the sweep (the check itself times out sooner). */
    static final Duration QUIET = Duration.ofMinutes(2);

    private final JobModeration moderation;
    private final ScamReviewer reviewer;
    private final CaseStore cases;
    private final Decision whenAiFails;
    private final TransactionTemplate transaction;

    Screening(JobModeration moderation, ScamReviewer reviewer, CaseStore cases,
              @Value("${kaaj.screening.when-ai-fails:REVIEW}") Decision whenAiFails,
              PlatformTransactionManager transactions) {
        this.moderation = moderation;
        this.reviewer = reviewer;
        this.cases = cases;
        this.whenAiFails = whenAiFails;
        this.transaction = new TransactionTemplate(transactions);
    }

    /** Step 1, during the submit and in its transaction: the rules. */
    @EventListener
    void onSubmitted(JobSubmitted event) {
        JobContent post = moderation.content(event.jobId()).orElse(null);
        if (post == null || post.status() != JobStatus.IN_REVIEW) return;
        List<Finding> findings = JobRuleChecks.check(post);
        if (JobRuleChecks.flags(findings)) {
            apply(post, decide(findings, ScamReviewer.Outcome.State.NOT_ASKED, whenAiFails), findings, null);
        } else if (reviewer.enabled()) {
            moderation.hold(post.id(), JobModeration.SCREENING);      // step 2 reads it after the commit
        } else {
            apply(post, Decision.PUBLISH, findings, null);
        }
    }

    /** Step 2, after the submit's commit, on another thread: the AI check, for a post that is waiting for it. */
    @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
    void afterSubmit(JobSubmitted event) {
        check(event.jobId());
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "${kaaj.screening.sweep-every:PT5M}")
    void sweep() {
        for (UUID id : moderation.waitingForScreening(Instant.now().minus(QUIET), 20)) check(id);
    }

    void check(UUID jobId) {
        try {
            run(jobId);
        } catch (RuntimeException e) {
            // The post keeps waiting; the sweep tries again.
            log.error("Screening job {} failed", jobId, e);
        }
    }

    private void run(UUID jobId) {
        JobContent post = moderation.content(jobId).filter(Screening::waiting).orElse(null);
        if (post == null) return;   // decided during the submit, or by an earlier check
        ScamReviewer.Outcome ai = reviewer.review(post);          // seconds; no transaction is open
        transaction.executeWithoutResult(status -> {
            JobContent current = moderation.content(jobId).orElse(null);
            if (current == null || !waiting(current) || !Objects.equals(current.updatedAt(), post.updatedAt())) return;
            List<Finding> findings = new ArrayList<>(JobRuleChecks.check(current));
            if (ai.state() == ScamReviewer.Outcome.State.ANSWERED && ai.assessment().worthAReview()) {
                List<String> flags = ai.assessment().redFlags();
                findings.add(new Finding(Finding.Kind.REVIEW, Finding.AI_HIGH_RISK,
                        flags == null || flags.isEmpty() ? null : String.join(" · ", flags)));
            }
            Decision decision = decide(findings, ai.state(), whenAiFails);
            if (decision == Decision.REVIEW && ai.state() == ScamReviewer.Outcome.State.FAILED
                    && !JobRuleChecks.needsReview(findings)) {
                findings.add(new Finding(Finding.Kind.REVIEW, Finding.AI_UNAVAILABLE, null));   // says why, for the admin
            }
            apply(current, decision, findings, ai.assessment());
        });
    }

    /** The decision table (the class comment), as a pure function for the tests. A failure never blocks. */
    static Decision decide(List<Finding> findings, ScamReviewer.Outcome.State ai, Decision whenAiFails) {
        if (JobRuleChecks.blocks(findings)) return Decision.BLOCK;
        if (JobRuleChecks.needsReview(findings)) return Decision.REVIEW;
        if (ai == ScamReviewer.Outcome.State.FAILED) return whenAiFails == Decision.BLOCK ? Decision.REVIEW : whenAiFails;
        return Decision.PUBLISH;
    }

    private void apply(JobContent post, Decision decision, List<Finding> findings, ScamAssessment ai) {
        switch (decision) {
            case PUBLISH -> moderation.publish(post.id());
            case REVIEW -> {
                moderation.hold(post.id(), JobModeration.SCREENING_REVIEW);
                cases.openOrUpdate(CaseStore.JOB, post.id(), "SCREENING", findings, ai, "REVIEW");
            }
            case BLOCK -> {
                moderation.block(post.id(), JobModeration.SCREENING_BLOCKED);
                cases.openOrUpdate(CaseStore.JOB, post.id(), "SCREENING", findings, ai, "BLOCK");
            }
        }
        log.info("Screened job {}: {} {}", post.id(), decision, findings.stream().map(Finding::code).distinct().toList());
    }

    private static boolean waiting(JobContent post) {
        return post.status() == JobStatus.IN_REVIEW && JobModeration.SCREENING.equals(post.statusReason());
    }
}
