package app.kaaj.identity;

import java.util.UUID;

/**
 * Suspending and reactivating accounts, for moderation: an admin suspends a scam employer from the case queue (M3-6).
 * Every change is written to the audit log in the caller's transaction. A suspended user can't sign in, and their open
 * session stops working on their next request.
 */
public interface UserAdmin {

    /**
     * @throws app.kaaj.shared.ApiException 400 {@code user.suspend-self} for the acting admin's own account,
     *                                      400 {@code user.suspend-admin} for another admin,
     *                                      404 {@code user.not-found}
     */
    void suspend(UUID userId, UUID actorId, String reason);

    void reactivate(UUID userId, UUID actorId, String reason);

    /** False for a suspended or unknown account. */
    boolean isActive(UUID userId);
}
