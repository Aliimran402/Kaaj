package app.kaaj.credential.internal;

import java.util.Optional;

import app.kaaj.credential.DocumentType;

/**
 * Reads a licence or certificate into a {@link CredentialReading}. {@link GeminiCredentialReader} does it with
 * Gemini; tests use a stand-in. Public only for those tests.
 */
public interface CredentialReader {

    /**
     * @param expected  the type the job seeker chose (the model still reports what it really sees)
     * @param content   the stored photo (JPEG or PNG, re-encoded) or PDF
     * @param mediaType {@code image/jpeg}, {@code image/png} or {@code application/pdf}
     * @return the reading, or empty when it couldn't be read: AI is off, a timeout, the free quota, invalid output.
     *         Never throws: the upload must never be lost (the document then waits for an admin).
     */
    Optional<CredentialReading> read(DocumentType expected, byte[] content, String mediaType);
}
