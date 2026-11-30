package app.kaaj.credential;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The credential module's public API: job seekers' "Verified Skill/Licence" badges. The profile page shows them,
 * applicant lists (M3-2) show them, and matching (M3-1) counts them toward job requirements with
 * {@link app.kaaj.shared.DocumentCode#satisfies} and gives verified people a small boost.
 */
public interface CredentialBadges {

    /** The job seeker's verified documents that haven't expired, newest first. */
    List<CredentialBadge> of(UUID userId);

    /** Many job seekers at once (for example a page of applicants): one query. People without badges are left out. */
    Map<UUID, List<CredentialBadge>> ofAll(Collection<UUID> userIds);
}
