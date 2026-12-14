package app.kaaj.employer.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.identity.Role;
import app.kaaj.identity.RoleBoundData;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * An employer with a business profile can't be made a job seeker by an admin. Job posts need the business profile, so
 * this covers the posts (and their applicants) too.
 */
@Component
class EmployerRoleData implements RoleBoundData {

    private final EmployerRepository employers;

    EmployerRoleData(EmployerRepository employers) {
        this.employers = employers;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> heldBy(UUID userId, Role role) {
        return role == Role.EMPLOYER && employers.findByOwnerId(userId).isPresent() ? List.of("business-profile") : List.of();
    }
}
