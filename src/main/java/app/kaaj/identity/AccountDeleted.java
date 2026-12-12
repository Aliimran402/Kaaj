package app.kaaj.identity;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when an admin deletes a job seeker's or an employer's account, inside the deletion's transaction and
 * before the {@code app_user} row goes. Every module that keeps something of the account's deletes it in a plain
 * synchronous {@code @EventListener}, in the same transaction: if anything fails, nothing is deleted. Files are
 * removed only after the transaction commits.
 * <p>
 * A listener whose rows other modules' rows point to runs last: the trust module ({@code @Order(0)}) removes the
 * moderation cases about the posts while it can still find them, the job module ({@code @Order(1)}) removes the posts,
 * then the employer module ({@code @Order(2)}) removes the business profile they belong to. Rows that reference
 * {@code app_user} or {@code job} with {@code ON DELETE CASCADE} (applications, saved jobs) go with them in the database.
 *
 * @param userId    the deleted account
 * @param role      {@link Role#SEEKER} or {@link Role#EMPLOYER}; admin accounts are never deleted this way
 * @param deletedBy the admin who deleted it
 */
public record AccountDeleted(UUID userId, Role role, UUID deletedBy, Instant at) {}
