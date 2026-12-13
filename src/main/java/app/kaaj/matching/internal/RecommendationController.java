package app.kaaj.matching.internal;

import app.kaaj.identity.CurrentUser;
import app.kaaj.matching.internal.MatchViews.FeedView;
import app.kaaj.matching.internal.MatchViews.RadiusRequest;
import app.kaaj.matching.internal.MatchViews.RadiusView;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: "Jobs for you" (M3-1), the signed-in job seeker's ranked posts with reasons, and their travel radius.
 * Only SEEKER accounts reach /api/v1/seeker/** (SecurityConfig).
 */
@RestController
@RequestMapping("/api/v1/seeker/recommendations")
class RecommendationController {
    private final Feed feed;
    private final CurrentUser currentUser;

    RecommendationController(Feed feed, CurrentUser currentUser) {
        this.feed = feed;
        this.currentUser = currentUser;
    }

    /** A page of the feed, 20 posts; {@code cursor} is the previous page's {@code nextCursor}. */
    @GetMapping
    FeedView page(@RequestParam(required = false) String cursor) {
        return FeedView.of(feed.page(currentUser.id(), cursor));
    }

    /** How far the job seeker will travel to work, 1 to 100 km (10 until they choose). */
    @PutMapping("/radius")
    RadiusView radius(@Valid @RequestBody RadiusRequest body) {
        return new RadiusView(feed.setRadius(currentUser.id(), body.radiusKm()));
    }
}
