package app.kaaj.job;

import java.util.UUID;

/** A complete post was submitted. Scam screening (M3-6) will decide: publish, review or block it. */
public record JobSubmitted(UUID jobId, UUID employerId) {}
