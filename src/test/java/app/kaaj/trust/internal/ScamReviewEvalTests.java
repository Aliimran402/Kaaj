package app.kaaj.trust.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import app.kaaj.AiEvalSupport;
import app.kaaj.job.JobRuleChecks;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * M3-6's evaluation: each post of {@link ScamEvalSamples} goes to the real AI check ({@link GeminiScamReviewer}), and is
 * then decided the way {@link Screening} decides it: a post goes to an admin when the rules flag it or the AI finds it
 * worth a review. Required: the AI answers at least 22 of the 24 posts, Kaaj (rules and AI) sends at least 11 of the 12
 * scams to an admin, the AI on its own finds at least 6 of the 7 scams the rules miss, and at most 2 of the 12 fair posts
 * wait for an admin. Off by default (see {@link AiEvalSupport}):
 * <pre>
 *   .\mvnw.cmd test "-Dtest=ScamReviewEvalTests" "-Dai-eval=true"
 * </pre>
 */
@Tag("ai-eval")
@EnabledIfSystemProperty(named = "ai-eval", matches = "true")
class ScamReviewEvalTests extends AiEvalSupport {

    @Autowired ScamReviewer reviewer;

    @Test
    void scamsReachAnAdminAndFairPostsDoNot() {
        assertThat(reviewer.enabled()).as("the AI check is on").isTrue();
        List<String> lines = new ArrayList<>();
        int answered = 0, scamsCaught = 0, scams = 0, subtleFound = 0, subtle = 0, fairHeld = 0, fair = 0;
        for (ScamEvalSamples.Sample sample : ScamEvalSamples.ALL) {
            boolean rules = JobRuleChecks.flags(JobRuleChecks.check(sample.post()));
            ScamReviewer.Outcome outcome = reviewer.review(sample.post());
            boolean ok = outcome.state() == ScamReviewer.Outcome.State.ANSWERED;
            if (ok) answered++;
            boolean ai = ok && outcome.assessment().worthAReview();
            boolean toAdmin = rules || ai;
            switch (sample.kind()) {
                case SCAM_RULES -> {
                    scams++;
                    if (toAdmin) scamsCaught++;
                }
                case SCAM_SUBTLE -> {
                    scams++;
                    subtle++;
                    if (toAdmin) scamsCaught++;
                    if (ai) subtleFound++;
                }
                case FAIR -> {
                    fair++;
                    if (toAdmin) fairHeld++;
                }
            }
            String said = ok ? "%s money=%s off-platform=%s abroad=%s %s".formatted(outcome.assessment().risk(),
                    outcome.assessment().asksApplicantsForMoney(), outcome.assessment().movesContactOffPlatform(),
                    outcome.assessment().overseasJob(), outcome.assessment().redFlags()) : outcome.state().toString();
            boolean right = sample.scam() == toAdmin;
            lines.add("%s %-12s %-22s rules=%-5s ai=%-5s %s".formatted(right ? "ok " : "BAD", sample.kind(), sample.id(),
                    rules, ai, said));
            pause();
        }
        report("M3-6 scam screening (rules + Gemini)", lines,
                ("scams to an admin %d of %d (%d %%); scams only the AI found %d of %d; fair posts held %d of %d; "
                        + "AI answered %d of %d").formatted(scamsCaught, scams, percent(scamsCaught, scams), subtleFound,
                        subtle, fairHeld, fair, answered, ScamEvalSamples.ALL.size()));
        assertThat(answered).as("posts the AI answered").isGreaterThanOrEqualTo(22);
        assertThat(scamsCaught).as("scams sent to an admin").isGreaterThanOrEqualTo(11);
        assertThat(subtleFound).as("scams the rules miss that the AI found").isGreaterThanOrEqualTo(6);
        assertThat(fairHeld).as("fair posts held for an admin").isLessThanOrEqualTo(2);
    }
}
