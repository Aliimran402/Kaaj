package app.kaaj.identity;

import java.util.List;
import java.util.UUID;

/**
 * What an account keeps in another module because of its role: a job seeker's profile, documents or saved jobs, an
 * employer's business profile (which its posts need). An admin can change an account's role (job seeker ↔ employer)
 * only while it has none of these, so no row is ever left belonging to the wrong kind of account; otherwise the answer is
 * 409 {@code admin.user.role-has-data}, and the admin deletes the account instead.
 * <p>
 * A module whose rows belong to one role implements this as a bean; {@code identity} asks each one before the change.
 * Like the {@link AccountDeleted} listeners, a new module that keeps such rows adds an implementation.
 */
public interface RoleBoundData {

    /** Short names of what the account has in this module as {@code role} (e.g. {@code "seeker-profile"}); empty if none. */
    List<String> heldBy(UUID userId, Role role);
}
