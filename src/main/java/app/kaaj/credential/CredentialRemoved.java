package app.kaaj.credential;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import app.kaaj.shared.DocumentCode;

/** Published when a job seeker removes a verified document: its badge is gone. */
public record CredentialRemoved(UUID userId, UUID documentId, List<DocumentCode> codes, Instant at) {}
