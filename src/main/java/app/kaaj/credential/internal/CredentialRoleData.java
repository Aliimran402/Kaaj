package app.kaaj.credential.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.identity.Role;
import app.kaaj.identity.RoleBoundData;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A job seeker who uploaded a licence or certificate can't be made an employer by an admin. */
@Component
class CredentialRoleData implements RoleBoundData {

    private final SeekerDocumentRepository documents;

    CredentialRoleData(SeekerDocumentRepository documents) {
        this.documents = documents;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> heldBy(UUID userId, Role role) {
        return role == Role.SEEKER && documents.existsByUserId(userId) ? List.of("documents") : List.of();
    }
}
