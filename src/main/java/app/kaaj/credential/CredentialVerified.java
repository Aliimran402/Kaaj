package app.kaaj.credential;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.shared.DocumentCode;

/**
 * Published when a document is verified, by the rules or by an admin: its codes now count as the job seeker's badges
 * (matching, M3-1, can re-rank the person). {@code expiresOn} is null for a document that doesn't expire.
 */
public record CredentialVerified(UUID userId, UUID documentId, List<DocumentCode> codes, LocalDate expiresOn,
                                 Instant at) {}
