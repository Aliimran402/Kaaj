package app.kaaj.review.internal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Public fields only. A hire connects two accounts, but a review never identifies the worker or job. */
final class ReviewViews {
    record Business(UUID id, String name, String kind, boolean verified, Instant createdAt, Instant verifiedAt) {}
    record Opening(UUID id, String titleBn, String titleEn) {}
    record Rating(long total, double average) {}
    record Review(UUID id, int rating, String comment, Instant updatedAt) {}
    record Recent(UUID id, int rating, String comment, Instant updatedAt, UUID businessId, String name) {}
    record Profile(Business business, List<Opening> openings, Rating rating, List<Review> reviews, boolean hasMore,
                   boolean canReview, Review ownReview) {}
}
