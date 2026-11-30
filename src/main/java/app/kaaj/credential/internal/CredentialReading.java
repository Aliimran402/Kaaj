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
        @JsonPropertyDescription("What the document is: DRIVING_LICENCE, VOCATIONAL_CERT, TRAINING_CERT, or OTHER for anything else")
        Kind kind,
        @JsonPropertyDescription("The holder's name exactly as printed, in the script it is printed in")
        String holderName,
        @JsonPropertyDescription("The holder's name in Latin letters, transliterated if it is printed in Bangla")
        String holderNameLatin,
        @JsonPropertyDescription("The licence, registration or certificate number as printed, digits as 0-9")
        String number,
        @JsonPropertyDescription("Driving licence: the vehicle classes as printed. Certificate: the trade or course as printed")
        String category,
        @JsonPropertyDescription("Driving licence: PROFESSIONAL or NON_PROFESSIONAL as printed; otherwise NOT_SHOWN")
        LicenceType licenceType,
        @JsonPropertyDescription("Issue date as YYYY-MM-DD, or empty")
        String issueDate,
        @JsonPropertyDescription("Last day the document is valid as YYYY-MM-DD, or empty if there is none")
        String expiryDate,
        @JsonPropertyDescription("How sure the reading of each field is, from 0 to 1")
        Confidence confidence,
        @JsonPropertyDescription("Names of the fields that couldn't be read")
        List<String> unreadable) {

    public enum Kind { DRIVING_LICENCE, VOCATIONAL_CERT, TRAINING_CERT, OTHER }

    public enum LicenceType { PROFESSIONAL, NON_PROFESSIONAL, NOT_SHOWN }

    /** From 0 (couldn't read it) to 1 (certain). Boxed, so a missing value in the model's JSON reads as 0. */
    public record Confidence(Double holderName, Double number, Double category, Double issueDate, Double expiryDate) {

        static double of(Double value) { return value == null ? 0 : value; }
    }
}
