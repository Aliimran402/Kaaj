package app.kaaj.credential;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import app.kaaj.shared.DocumentCode;

/**
 * One "Verified Skill/Licence" badge: a verified document that hasn't expired. Never the document number or the photo.
 *
 * @param codes     what the document proves, for job requirements and matching ({@link DocumentCode#satisfies})
 * @param category  the licence classes or the trade as printed on the document, or null
 * @param expiresOn the last day the document is valid, or null when it doesn't expire
 */
public record CredentialBadge(UUID documentId, DocumentType type, List<DocumentCode> codes, String category,
                              LocalDate expiresOn) {}
