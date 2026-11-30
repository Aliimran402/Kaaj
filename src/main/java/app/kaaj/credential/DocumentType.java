package app.kaaj.credential;

/**
 * The documents a job seeker can have verified. Business documents (trade licences, national IDs) belong to employer
 * verification, and Kaaj never collects job seekers' national ID numbers.
 */
public enum DocumentType {
    /** A BRTA driving licence, with its vehicle classes and whether it is professional. */
    DRIVING_LICENCE,
    /** A vocational certificate for a trade, for example from BTEB or NSDA. */
    VOCATIONAL_CERT,
    /** A certificate from a training course. */
    TRAINING_CERT;

    public boolean isLicence() { return this == DRIVING_LICENCE; }
}
