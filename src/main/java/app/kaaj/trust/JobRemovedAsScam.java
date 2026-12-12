package app.kaaj.trust;

import java.util.UUID;

/** A moderator removed a post as a scam (M3-6). Notifications warn the people who applied to it. */
public record JobRemovedAsScam(UUID jobId, UUID employerId) {}
