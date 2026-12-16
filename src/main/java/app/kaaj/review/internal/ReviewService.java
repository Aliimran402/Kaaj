package app.kaaj.review.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.review.internal.ReviewViews.*;
import app.kaaj.shared.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class ReviewService {
    private static final int PAGE_SIZE = 10;
    private final ReviewStore store;

    ReviewService(ReviewStore store) {
        this.store = store;
    }

    List<Recent> latest() {
        return store.latest();
    }

    Profile profile(UUID id, UUID seeker, int page) {
        Business business = business(id);
        var reviews = store.reviews(id, (long) page * PAGE_SIZE, PAGE_SIZE);
        var rating = store.rating(id);
        boolean hired = seeker != null && store.hired(id, seeker);
        return new Profile(business, store.openings(id), rating, reviews, (page + 1L) * PAGE_SIZE < rating.total(),
                hired, hired ? store.own(id, seeker).orElse(null) : null);
    }

    @Transactional
    void save(UUID id, UUID seeker, int rating, String comment) {
        business(id);
        if (!store.hired(id, seeker)) throw ApiException.forbidden("review.hire.required");
        String text = comment.strip();
        if (text.codePointCount(0, text.length()) < 10) throw ApiException.badRequest("review.comment.invalid");
        store.save(id, seeker, rating, text);
    }

    @Transactional
    void delete(UUID id, UUID seeker) {
        store.delete(id, seeker);
    }

    private Business business(UUID id) {
        return store.business(id).orElseThrow(() -> ApiException.notFound("review.business.missing"));
    }
}
