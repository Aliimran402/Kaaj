package app.kaaj.identity.internal;

import java.util.Map;
import java.util.UUID;

import app.kaaj.identity.AuditLog;
import app.kaaj.identity.Role;
import app.kaaj.identity.UserAdmin;
import app.kaaj.identity.UserStatus;
import app.kaaj.shared.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link UserAdmin}: suspend and reactivate accounts, each with an audit entry (M3-6). */
@Service
@Transactional
class UserAdminService implements UserAdmin {

    private final AppUserRepository users;
    private final UserStatusCache statuses;
    private final AuditLog audit;

    UserAdminService(AppUserRepository users, UserStatusCache statuses, AuditLog audit) {
        this.users = users;
        this.statuses = statuses;
        this.audit = audit;
    }

    @Override
    public void suspend(UUID userId, UUID actorId, String reason) {
        if (userId.equals(actorId)) throw ApiException.badRequest("user.suspend-self");
        AppUser user = users.findById(userId).orElseThrow(() -> ApiException.notFound("user.not-found"));
        if (user.getRole() == Role.ADMIN) throw ApiException.badRequest("user.suspend-admin");
        if (user.isActive()) {
            user.changeStatus(UserStatus.SUSPENDED);
            audit.record(actorId, "USER_SUSPENDED", "user:" + userId, Map.of("reason", reason == null ? "" : reason));
        }
        statuses.forget(userId);
    }

    @Override
    public void reactivate(UUID userId, UUID actorId, String reason) {
        AppUser user = users.findById(userId).orElseThrow(() -> ApiException.notFound("user.not-found"));
        if (!user.isActive()) {
            user.changeStatus(UserStatus.ACTIVE);
            audit.record(actorId, "USER_REACTIVATED", "user:" + userId, Map.of("reason", reason == null ? "" : reason));
        }
        statuses.forget(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(UUID userId) {
        return users.findById(userId).map(AppUser::isActive).orElse(false);
    }
}
