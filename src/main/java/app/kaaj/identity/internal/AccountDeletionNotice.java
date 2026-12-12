package app.kaaj.identity.internal;

import java.time.Duration;
import java.time.Instant;

import app.kaaj.identity.Role;

/**
 * Published by {@link UserAdminService#delete} inside the deletion's transaction; {@link DeletionNoticeMailer} emails
 * it to the person only after the commit. Internal: other modules hear {@link app.kaaj.identity.AccountDeleted}.
 *
 * @param email        the deleted account's email address, where the notice goes
 * @param reason       the admin's reason, trimmed
 * @param blockedFor   how long the email can't make a new account
 * @param blockedUntil when that ends
 */
record AccountDeletionNotice(String email, Role role, String reason, Duration blockedFor, Instant blockedUntil) {}
