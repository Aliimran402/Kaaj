package app.kaaj.seeker.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.identity.Role;
import app.kaaj.identity.RoleBoundData;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A job seeker with a profile can't be made an employer by an admin: the profile belongs to a job seeker. */
@Component
class SeekerRoleData implements RoleBoundData {

    private final SeekerProfileRepository profiles;

    SeekerRoleData(SeekerProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> heldBy(UUID userId, Role role) {
        return role == Role.SEEKER && profiles.findByOwnerId(userId).isPresent() ? List.of("seeker-profile") : List.of();
    }
}
