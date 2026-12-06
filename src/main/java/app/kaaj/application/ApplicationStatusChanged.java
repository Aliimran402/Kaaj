package app.kaaj.application;

import java.util.UUID;

/**
 * An application moved on: the employer viewed or decided it, or the job seeker withdrew it ({@code to} WITHDRAWN).
 * Notifications (M3-3) can tell the job seeker or the employer.
 */
public record ApplicationStatusChanged(UUID applicationId, UUID jobId, UUID employerId, UUID seekerUserId,
                                       ApplicationStatus from, ApplicationStatus to) {}
