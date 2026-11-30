package app.kaaj.credential;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.shared.DocumentCode;

/**
 * Published once, 30 days (or less) before a verified document expires, by the daily job. Notifications (M3-4) turn it
 * into a reminder to renew the document and upload the new one.
 */
public record CredentialExpiring(UUID userId, UUID documentId, List<DocumentCode> codes, LocalDate expiresOn) {}
