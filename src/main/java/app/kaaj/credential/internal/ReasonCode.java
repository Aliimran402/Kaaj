package app.kaaj.credential.internal;

/**
 * Why the automatic check didn't verify a document. The web app shows each one in plain Bangla or English, with what
 * to do next (retake the photo, fix the profile name, or wait for an admin).
 */
enum ReasonCode {
    /** Gemini couldn't read it: AI is off, a timeout, the free quota, or output that wasn't valid. */
    UNREADABLE,
    /** The photo isn't the kind of document the person chose (for example a national ID card). */
    WRONG_TYPE,
    /** No holder's name could be read. */
    NAME_MISSING,
    /** The name on the document doesn't match the profile's name closely enough. */
    NAME_MISMATCH,
    /** The person has no profile name to compare with. */
    NO_PROFILE,
    /** A field the decision needs was read with a confidence under 0.8 (blurred, dark, cut off). */
    LOW_CONFIDENCE,
    /** The document number is missing or doesn't have the format of its type. */
    NUMBER_FORMAT,
    /** The licence classes, licence type or the certificate's trade couldn't be told. */
    CATEGORY_UNKNOWN,
    /** A driving licence without a readable expiry date. */
    EXPIRY_MISSING,
    /** The document has expired: it can't be verified. */
    EXPIRED,
    /** The same document number is already verified on another account. */
    DUPLICATE
}
