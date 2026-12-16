package app.kaaj.review.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.identity.Role;
import app.kaaj.review.internal.ReviewViews.Profile;
import app.kaaj.review.internal.ReviewViews.Recent;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class ReviewController {
    record Submission(@Min(1) @Max(5) int rating, @NotBlank @Size(max = 600) String comment) {}

    private final ReviewService reviews;
    private final CurrentUser current;

    ReviewController(ReviewService reviews, CurrentUser current) {
        this.reviews = reviews;
        this.current = current;
    }

    @GetMapping("/reviews/latest")
    List<Recent> latest() {
        return reviews.latest();
    }

    @GetMapping("/businesses/{id}/reviews")
    Profile profile(@PathVariable UUID id, @RequestParam(defaultValue = "0") @Min(0) int page) {
        return reviews.profile(id, current.has(Role.SEEKER) ? current.id() : null, page);
    }

    @PutMapping("/seeker/businesses/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(@PathVariable UUID id, @RequestBody @Valid Submission body) {
        reviews.save(id, current.id(), body.rating(), body.comment());
    }

    @DeleteMapping("/seeker/businesses/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id) {
        reviews.delete(id, current.id());
    }
}
