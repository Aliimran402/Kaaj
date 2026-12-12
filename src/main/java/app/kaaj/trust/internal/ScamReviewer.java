package app.kaaj.trust.internal;

import app.kaaj.job.JobContent;

/**
 * Model: the optional AI check of a post that passed the rules (context file §10.6). Its answer is advice: Java decides
 * ({@link Screening}).
 */
interface ScamReviewer {

    /** Whether the AI check runs: an AI key is set and {@code kaaj.screening.ai-check} is on. */
    boolean enabled();

    /** Reads the post (contact details removed, fenced as data). Never throws: a failure is {@link Outcome.State#FAILED}. */
    Outcome review(JobContent post);

    /** Whether the AI check ran, and what it said. */
    record Outcome(State state, ScamAssessment assessment) {

        enum State { NOT_ASKED, ANSWERED, FAILED }

        static Outcome notAsked() {
            return new Outcome(State.NOT_ASKED, null);
        }

        static Outcome failed() {
            return new Outcome(State.FAILED, null);
        }

        static Outcome answered(ScamAssessment assessment) {
            return new Outcome(State.ANSWERED, assessment);
        }
    }
}
