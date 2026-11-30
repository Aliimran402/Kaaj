package app.kaaj.credential.internal;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import app.kaaj.credential.DocumentType;

/**
 * Gemini's stand-in for the flow tests: it "reads" the reading a test registered for a marker inside the uploaded
 * PDF ({@link #pdf}). PDFs are stored as they are, so the marker survives the upload; anything else reads as
 * unreadable, like a failed AI call. Never calls a real AI service.
 */
public class StubCredentialReader implements CredentialReader {
    private static final Map<String, CredentialReading> READINGS = new ConcurrentHashMap<>();

    /** What the stand-in reads from a PDF made with {@code pdf(marker)}. */
    public static void when(String marker, CredentialReading reading) {
        READINGS.put(marker, reading);
    }

    /** A tiny PDF carrying the marker. */
    public static byte[] pdf(String marker) {
        return ("%PDF-1.7\n% " + marker + "\n1 0 obj << >> endobj\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);
    }

    @Override
    public Optional<CredentialReading> read(DocumentType expected, byte[] content, String mediaType) {
        String text = new String(content, StandardCharsets.ISO_8859_1);
        return READINGS.entrySet().stream()
                .filter(entry -> text.contains("% " + entry.getKey() + "\n"))
                .map(Map.Entry::getValue)
                .findFirst();
    }
}
