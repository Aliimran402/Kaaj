package app.kaaj.identity.internal;

import java.time.Instant;
import java.util.UUID;

import app.kaaj.identity.Role;
import app.kaaj.identity.UserStatus;

/** View: the JSON the admin's users page receives. */
final class UserViews {
    private UserViews() {}

    /** One account in the admin's list: how they sign in, never the password hash or the Google ID itself. */
    record AdminUserView(UUID id, String email, Role role, UserStatus status, boolean emailVerified,
                         boolean google, boolean password, Instant createdAt) {
        static AdminUserView of(AppUser user) {
            return new AdminUserView(user.getId(), user.getEmail(), user.getRole(), user.getStatus(),
                    user.isEmailVerified(), user.getGoogleSub() != null, user.getPasswordHash() != null,
                    user.getCreatedAt());
        }
    }
}
