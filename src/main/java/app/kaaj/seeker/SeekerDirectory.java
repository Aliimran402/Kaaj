package app.kaaj.seeker;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The seeker module's public API. One-click apply (M2-3) checks the profile exists, applicant review (M2-2) lists
 * applicants with it, and matching (M3-1) reads occupations, skills, area, wage and shifts from it.
 */
public interface SeekerDirectory {

    /** The profile of a user account with the SEEKER role, if they have created one. */
    Optional<SeekerSummary> findByOwner(UUID ownerUserId);

    /** Many at once, by owner (user) id, e.g. for a list of applicants: one query instead of one per person. */
    Map<UUID, SeekerSummary> findAllByOwner(Collection<UUID> ownerUserIds);
}
