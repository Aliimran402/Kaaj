package app.kaaj.credential.internal;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * The whole contract between Gemini and the rest of Kaaj: what the model read on one document. Every field is
 * present: a field that couldn't be read is an empty string with confidence 0 and is listed in {@code unreadable}.
 * Stored as JSON in {@code seeker_document.reading}; the photo is deleted later, these fields stay.
 * <p>
 * Public only so tests in other packages can build readings; other modules must not use it.
 */
public record CredentialReading(
        @JsonPropertyDescription("What the document is: Private vocational or training certificate, or OTHER including government-issued documents")
        Kind kind,
        @JsonPropertyDescription("The holder's name exactly as printed, in the script it is printed in")
        String holderName,
        @JsonPropertyDescription("The holder's name in Latin letters, transliterated if it is printed in Bangla")
        String holderNameLatin,
        @JsonPropertyDescription("The private certificate number as printed, digits as 0-9")
        String number,
        @JsonPropertyDescription("The trade or course as printed")
        String category,
        @JsonPropertyDescription("Issue date as YYYY-MM-DD, or empty")
        String issueDate,
        @JsonPropertyDescription("Last day the document is valid as YYYY-MM-DD, or empty if there is none")
        String expiryDate,
        @JsonPropertyDescription("How sure the reading of each field is, from 0 to 1")
        Confidence confidence,
        @JsonPropertyDescription("Names of the fields that couldn't be read")
        List<String> unreadable) {

    public enum Kind { PRIVATE_VOCATIONAL_CERT, PRIVATE_TRAINING_CERT, OTHER }


    /** From 0 (couldn't read it) to 1 (certain). Boxed, so a missing value in the model's JSON reads as 0. */
    public record Confidence(Double holderName, Double number, Double category, Double issueDate, Double expiryDate) {

        static double of(Double value) { return value == null ? 0 : value; }
    }
}
