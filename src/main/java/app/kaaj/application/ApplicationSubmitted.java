package app.kaaj.application;

import java.util.UUID;

/** A job seeker applied to a post, or applied again after withdrawing. Notifications (M3-3) can tell the employer. */
public record ApplicationSubmitted(UUID applicationId, UUID jobId, UUID employerId, UUID seekerUserId) {}
