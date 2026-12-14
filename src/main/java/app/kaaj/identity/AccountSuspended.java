package app.kaaj.identity;

import java.time.Instant;
import java.util.UUID;

/**
 * An admin suspended an account (from the users page, or from the moderation queue in M3-6). Published inside the
 * suspension's transaction, so a plain {@code @EventListener} that changes its own rows is part of it: the job module
 * takes a suspended employer's posts offline (see {@code job.internal.AccountStatusJobsListener}).
 */
public record AccountSuspended(UUID userId, Role role, UUID suspendedBy, Instant at) {}
