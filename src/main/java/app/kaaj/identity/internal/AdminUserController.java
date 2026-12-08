package app.kaaj.identity.internal;

import java.util.Map;
import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.identity.Role;
import app.kaaj.identity.internal.UserViews.AdminUserView;
import app.kaaj.shared.CursorPage;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller: the admin's users page. Lists job seeker and employer accounts and deletes one with everything that
 * belongs to it. Only ADMIN accounts reach /api/v1/admin/**.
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

    /** Deletes the account with its profile, documents, posts, applications and saved jobs. Can't be undone. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id) {
        admin.delete(currentUser.id(), id);
    }
}
