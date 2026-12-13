package app.kaaj.application;

import java.time.Instant;
import java.util.UUID;

/**
 * One job application, as other modules see it through {@link Hiring}: who applied to which post, and where it stands.
 * The timeline and the employer's notes stay inside the application module.
 *
 * @param seekerUserId the job seeker's user account
 * @param appliedAt    the last time they applied (again)
 * @param updatedAt    the last status change
 */
public record ApplicationSummary(UUID id, UUID jobId, UUID seekerUserId, ApplicationStatus status, Instant appliedAt,
                                 Instant updatedAt) {}
