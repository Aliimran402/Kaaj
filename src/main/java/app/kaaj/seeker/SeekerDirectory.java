package app.kaaj.seeker;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The seeker module's public API. One-click apply (M2-2) checks the profile exists and shows employers their
 * applicants with it, and matching (M3-1) reads occupations, skills, area, wage and shifts from it.
 */
public interface SeekerDirectory {

    /** The profile of a user account with the SEEKER role, if they have created one. */
    Optional<SeekerSummary> findByOwner(UUID ownerUserId);

    /** Many at once, by owner (user) id, e.g. for a list of applicants: one query instead of one per person. */
    Map<UUID, SeekerSummary> findAllByOwner(Collection<UUID> ownerUserIds);

    /**
     * The job seeker's mobile number (01XXXXXXXXX). The profile page promises it is shown only to employers the job
     * seeker applied to: call this only after checking that (one-click apply, M2-2, does), never for a list or search.
     */
    Optional<String> phoneOf(UUID ownerUserId);
}
