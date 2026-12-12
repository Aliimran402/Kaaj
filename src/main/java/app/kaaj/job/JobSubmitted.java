package app.kaaj.job;

import java.util.UUID;

/**
 * A complete post went to review: on submit, or after an edit of a live post that the rule checks flagged. Scam
 * screening (M3-6) decides: publish, review or block it ({@link JobModeration}).
 */
public record JobSubmitted(UUID jobId, UUID employerId) {}
