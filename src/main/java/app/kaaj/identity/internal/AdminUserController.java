package app.kaaj.identity.internal;

import java.util.Map;
import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.identity.Role;
import app.kaaj.identity.UserStatus;
import app.kaaj.identity.internal.UserViews.AdminUserView;
import app.kaaj.shared.CursorPage;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller: the admin's users page. Lists job seeker and employer accounts; suspends, reactivates, changes the role of
 * or deletes one, each with the admin's reason and an audit entry. Only ADMIN accounts reach /api/v1/admin/**.
 */
@RestController
@RequestMapping("/api/v1/admin/users")
class AdminUserController {

    private final UserAdminService admin;
    private final CurrentUser currentUser;

    AdminUserController(UserAdminService admin, CurrentUser currentUser) {
        this.admin = admin;
        this.currentUser = currentUser;
    }

    /** ?role=SEEKER or EMPLOYER (both when left out), ?q= part of the email, then ?cursor= from nextCursor. */
    @GetMapping
    CursorPage<AdminUserView> list(@RequestParam(required = false) Role role,
                                   @RequestParam(required = false) String q,
                                   @RequestParam(required = false) String cursor,
                                   @RequestParam(defaultValue = "20") int size) {
        return admin.list(role, q, cursor, size).map(AdminUserView::of);
    }

    /** How many job seekers and employers there are, for the tab labels. */
    @GetMapping("/counts")
    Map<Role, Long> counts() {
        return admin.counts();
    }

    /**
     * {@code reason}: why the admin deletes the account (required, 10–500 characters); it goes to the audit log and to
     * the person by email. {@code blockSeconds}: how long the email can't make a new account (required, 30–86400).
     */
    record DeleteRequest(String reason, Long blockSeconds) {}

    /**
     * Deletes the account with its profile, documents, posts, applications and saved jobs. Can't be undone. The body
     * {@code {"reason": "...", "blockSeconds": 3600}} is required: without it the answer is 400
     * {@code admin.user.reason-required}.
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id, @RequestBody(required = false) DeleteRequest body) {
        admin.delete(currentUser.id(), id, body == null ? null : body.reason(), body == null ? null : body.blockSeconds());
    }

    /** {@code reason}: why the admin suspends or reactivates the account (required, 10–500 characters; audit log). */
    record ReasonRequest(String reason) {}

    /**
     * Suspends the account: the person's session ends on their next request, they can't sign in, and an employer's
     * posts go offline. 400 {@code admin.user.reason-*} without a good reason; 403 {@code admin.user.protected} for an
     * admin; 404 {@code admin.user.not-found}. Suspending a suspended account changes nothing.
     */
    @PostMapping("/{id}/suspend")
    AdminUserView suspend(@PathVariable UUID id, @RequestBody(required = false) ReasonRequest body) {
        return AdminUserView.of(admin.changeStatus(currentUser.id(), id, UserStatus.SUSPENDED,
                body == null ? null : body.reason()));
    }

    /** Reactivates a suspended account; an employer gets the posts the suspension took offline back, paused. */
    @PostMapping("/{id}/reactivate")
    AdminUserView reactivate(@PathVariable UUID id, @RequestBody(required = false) ReasonRequest body) {
        return AdminUserView.of(admin.changeStatus(currentUser.id(), id, UserStatus.ACTIVE,
                body == null ? null : body.reason()));
    }

    /** {@code role}: SEEKER or EMPLOYER; {@code reason}: required, 10–500 characters (audit log). */
    record RoleRequest(Role role, String reason) {}

    /**
     * Changes a job seeker into an employer or back, while the account has nothing of its current role: 409
     * {@code admin.user.role-has-data} otherwise, 409 {@code admin.user.role-same} for its own role, 400
     * {@code admin.user.role} for anything but SEEKER or EMPLOYER. The person signs in again with the new role.
     */
    @PutMapping("/{id}/role")
    AdminUserView changeRole(@PathVariable UUID id, @RequestBody(required = false) RoleRequest body) {
        return AdminUserView.of(admin.changeRole(currentUser.id(), id, body == null ? null : body.role(),
                body == null ? null : body.reason()));
    }
}
