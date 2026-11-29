package app.kaaj.shared.internal;

import java.time.Duration;
import java.util.List;

import app.kaaj.shared.Taxonomy;
import app.kaaj.shared.Taxonomy.Occupation;
import app.kaaj.shared.Taxonomy.Skill;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller: the occupation and skill lists for pickers in the web app. Public (SecurityConfig permits GET
 * /api/v1/taxonomy/**): the lists hold nothing private, and the job search needs them before anyone signs in.
 */
@RestController
@RequestMapping("/api/v1/taxonomy")
class TaxonomyController {
    private static final CacheControl AN_HOUR = CacheControl.maxAge(Duration.ofHours(1)).cachePublic();

    private final Taxonomy taxonomy;

    TaxonomyController(Taxonomy taxonomy) {
        this.taxonomy = taxonomy;
    }

    /** ?q= searches Bangla, Banglish and English ("driver", "ড্রাইভার", "raj mistri"); without it, all of them. */
    @GetMapping("/occupations")
    ResponseEntity<List<Occupation>> occupations(@RequestParam(required = false) String q) {
        return ResponseEntity.ok().cacheControl(AN_HOUR).body(taxonomy.searchOccupations(q));
    }

    /** ?occupation= the skills that go with one occupation; ?q= search by name; neither: all of them. */
    @GetMapping("/skills")
    ResponseEntity<List<Skill>> skills(@RequestParam(required = false) String occupation,
                                       @RequestParam(required = false) String q) {
        return ResponseEntity.ok().cacheControl(AN_HOUR).body(taxonomy.skills(occupation, q));
    }
}
