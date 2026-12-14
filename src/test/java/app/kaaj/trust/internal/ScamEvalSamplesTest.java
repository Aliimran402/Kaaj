package app.kaaj.trust.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import app.kaaj.job.JobRuleChecks;
import org.junit.jupiter.api.Test;

/**
 * M3-6's evaluation set is what it says it is, with no AI: the rules flag each "rules" scam, and no fair post. The
 * "subtle" scams are the ones the rules miss today; if a new rule catches one, it moves to the rules group.
 */
class ScamEvalSamplesTest {

    @Test
    void theSetIsSortedTheWayTheRulesSeeIt() {
        Set<String> ids = new HashSet<>();
        int scams = 0;
        for (ScamEvalSamples.Sample sample : ScamEvalSamples.ALL) {
            assertThat(ids.add(sample.id())).as("unique id %s", sample.id()).isTrue();
            boolean flagged = JobRuleChecks.flags(JobRuleChecks.check(sample.post()));
            assertThat(flagged).as("the rules flag %s", sample.id())
                    .isEqualTo(sample.kind() == ScamEvalSamples.Kind.SCAM_RULES);
            if (sample.scam()) scams++;
        }
        assertThat(ScamEvalSamples.ALL).hasSize(24);
        assertThat(scams).isEqualTo(12);
    }
}
