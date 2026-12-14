package app.kaaj.matching.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.identity.Role;
import app.kaaj.identity.RoleBoundData;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A job seeker with saved jobs can't be made an employer by an admin (applying needs a profile, checked by seeker). */
@Component
class MatchingRoleData implements RoleBoundData {

    private final SavedJobRepository saved;

    MatchingRoleData(SavedJobRepository saved) {
        this.saved = saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> heldBy(UUID userId, Role role) {
        return role == Role.SEEKER && saved.countByIdUserId(userId) > 0 ? List.of("saved-jobs") : List.of();
    }
}
