package app.kaaj.credential;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.shared.DocumentCode;

/** Published by the daily job when a verified document has expired: its badge is gone. */
public record CredentialExpired(UUID userId, UUID documentId, List<DocumentCode> codes, LocalDate expiredOn) {}
