package app.kaaj.employer.internal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import app.kaaj.employer.EmployerKind;
import app.kaaj.employer.VerificationStatus;

/** View: the JSON the employer module sends. Controllers turn the model into these records and nothing else. */
final class EmployerViews {
    private EmployerViews() {}

    /** What the employer sees of their own profile. */
    record ProfileView(
            UUID id, String name, EmployerKind kind, String address, Double latitude, Double longitude,
            String contactPerson, String contactPhone, String contactEmail,
            VerificationStatus status, String verificationNote, Instant submittedAt, Instant verifiedAt,
            Instant createdAt, boolean verified, List<String> missing) {

        static ProfileView of(Employer e) {
            return new ProfileView(e.getId(), e.getName(), e.getKind(), e.getAddress(), e.getLatitude(),
                    e.getLongitude(), e.getContactPerson(), e.getContactPhone(), e.getContactEmail(),
                    e.getVerificationStatus(), e.getVerificationNote(), e.getSubmittedAt(), e.getVerifiedAt(),
                    e.getCreatedAt(), e.isVerified(), e.missingForReview());
        }
    }

    /** The business and contact details submitted for review. */
    record AdminEmployerView(
            UUID id, String name, EmployerKind kind, String address, Double latitude, Double longitude,
            String contactPerson, String contactPhone, String contactEmail, String ownerEmail,
            VerificationStatus status, String verificationNote, Instant submittedAt, Instant verifiedAt,
            Instant createdAt) {

        static AdminEmployerView of(EmployerVerificationService.Review review) {
            Employer e = review.employer();
            return new AdminEmployerView(e.getId(), e.getName(), e.getKind(), e.getAddress(), e.getLatitude(),
                    e.getLongitude(), e.getContactPerson(), e.getContactPhone(), e.getContactEmail(),
                    review.ownerEmail(), e.getVerificationStatus(), e.getVerificationNote(),
                    e.getSubmittedAt(), e.getVerifiedAt(), e.getCreatedAt());
        }
    }
}
