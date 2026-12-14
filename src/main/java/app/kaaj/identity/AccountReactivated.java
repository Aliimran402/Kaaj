package app.kaaj.identity;

import java.time.Instant;
import java.util.UUID;

/**
 * An admin reactivated a suspended account. Published inside the transaction, like {@link AccountSuspended}: the job
 * module gives the employer back the posts the suspension took offline, paused, for them to resume.
 */
public record AccountReactivated(UUID userId, Role role, UUID reactivatedBy, Instant at) {}
