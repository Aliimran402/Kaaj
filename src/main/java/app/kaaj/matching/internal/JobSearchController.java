package app.kaaj.matching.internal;

import java.util.Optional;
import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.identity.KaajUser;
import app.kaaj.identity.Role;
import app.kaaj.matching.internal.SearchViews.SearchRequest;
import app.kaaj.matching.internal.SearchViews.SearchResultView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: job search, {@code GET /api/v1/jobs} (open to everyone in SecurityConfig; one post is
 * {@code GET /api/v1/jobs/{id}} in the job module). A signed-in job seeker who sends no point gets distances from their
 * home area. The rate limit counts per account, or per network address for guests.
 */
@RestController
class JobSearchController {

    private final SearchService search;
    private final CurrentUser currentUser;

    JobSearchController(SearchService search, CurrentUser currentUser) {
        this.search = search;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/v1/jobs")
    SearchResultView search(@Valid @ModelAttribute SearchRequest request, HttpServletRequest http) {
        Optional<KaajUser> user = currentUser.get();
        UUID seekerId = user.filter(u -> u.role() == Role.SEEKER).map(KaajUser::id).orElse(null);
        String limitKey = user.map(u -> "user:" + u.id()).orElseGet(() -> "ip:" + http.getRemoteAddr());
        return SearchResultView.of(search.search(request.toCriteria(), seekerId, limitKey));
    }
}
