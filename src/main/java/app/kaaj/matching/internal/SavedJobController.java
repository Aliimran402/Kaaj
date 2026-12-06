package app.kaaj.matching.internal;

import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.matching.internal.SearchViews.SavedIdsView;
import app.kaaj.matching.internal.SearchViews.SavedJobView;
import app.kaaj.shared.CursorPage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: the signed-in job seeker's saved jobs. Only SEEKER accounts reach /api/v1/seeker/** (SecurityConfig), and
 * each one only ever sees and changes their own.
 */
@RestController
@RequestMapping("/api/v1/seeker/saved-jobs")
class SavedJobController {

    private final SearchService search;
    private final CurrentUser currentUser;

    SavedJobController(SearchService search, CurrentUser currentUser) {
        this.search = search;
        this.currentUser = currentUser;
    }

    /** The saved jobs, the most recently saved first, 20 a page; closed posts are marked. */
    @GetMapping
    CursorPage<SavedJobView> list(@RequestParam(required = false) String cursor) {
        return SavedJobView.page(search.savedJobs(currentUser.id(), cursor));
    }

    /** Only the ids, for the bookmark on every card and job page. */
    @GetMapping("/ids")
    SavedIdsView ids() {
        return new SavedIdsView(search.savedIds(currentUser.id()));
    }

    /** Saves a live post; saving it again changes nothing. */
    @PutMapping("/{jobId}")
    ResponseEntity<Void> save(@PathVariable UUID jobId) {
        search.save(currentUser.id(), jobId);
        return ResponseEntity.noContent().build();
    }

    /** Removes a saved job; removing one that isn't saved changes nothing. */
    @DeleteMapping("/{jobId}")
    ResponseEntity<Void> remove(@PathVariable UUID jobId) {
        search.unsave(currentUser.id(), jobId);
        return ResponseEntity.noContent().build();
    }
}
