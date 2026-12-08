package app.kaaj.identity.internal;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.AuditLog;
import app.kaaj.identity.Role;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: the admin's list of job seeker and employer accounts, and deleting one of them with everything it owns.
 * Admin accounts are never listed or deleted here.
 */
@Service
@Transactional
class UserAdminService {

    private static final Logger log = LoggerFactory.getLogger(UserAdminService.class);

    /** The roles an admin can see and delete on the users page. */
    static final Set<Role> MANAGED = EnumSet.of(Role.SEEKER, Role.EMPLOYER);

    private final AppUserRepository users;
    private final EmailCodeRepository codes;
    private final AuditLog auditLog;
    private final ApplicationEventPublisher events;

    UserAdminService(AppUserRepository users, EmailCodeRepository codes, AuditLog auditLog,
                     ApplicationEventPublisher events) {
        this.users = users;
        this.codes = codes;
        this.auditLog = auditLog;
        this.events = events;
    }

    /** Newest accounts first; {@code role} null means job seekers and employers, {@code query} searches the email. */
    @Transactional(readOnly = true)
    CursorPage<AppUser> list(Role role, String query, String cursor, int size) {
        if (role != null && !MANAGED.contains(role)) throw ApiException.badRequest("admin.user.role");
        Set<Role> roles = role == null ? MANAGED : EnumSet.of(role);
        String cleaned = query == null ? "" : query.strip().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "");
        String pattern = "%" + cleaned + "%";
        int pageSize = Math.clamp(size, 1, 50);
        PageRequest page = PageRequest.of(0, pageSize + 1);   // one more than asked: is there a next page?
        List<AppUser> rows;
        if (cursor == null || cursor.isBlank()) {
            rows = users.listFirstPage(roles, pattern, page);
        } else {
            Cursor after = Cursor.decode(cursor);
            rows = users.listAfter(roles, pattern, after.at(), after.id(), page);
        }
        if (rows.size() <= pageSize) return new CursorPage<>(rows, null);
        List<AppUser> items = List.copyOf(rows.subList(0, pageSize));
        AppUser last = items.getLast();
        return new CursorPage<>(items, new Cursor(last.getCreatedAt(), last.getId()).encode());
    }

    /** How many job seeker and employer accounts there are, for the tab labels. */
    @Transactional(readOnly = true)
    Map<Role, Long> counts() {
        Map<Role, Long> counts = new EnumMap<>(Role.class);
        for (Role role : MANAGED) counts.put(role, users.countByRole(role));
        return counts;
    }

    /**
     * Deletes the account and everything that belongs to it, in one transaction: each module removes its own rows
     * when it hears {@link AccountDeleted} (see there), then the account itself and its email codes go. The audit log
     * keeps one row saying which admin deleted which account and role, without the email.
     */
    void delete(UUID adminId, UUID userId) {
        AppUser user = users.lockById(userId).orElseThrow(() -> ApiException.notFound("admin.user.not-found"));
        if (!MANAGED.contains(user.getRole())) throw ApiException.forbidden("admin.user.protected");

        events.publishEvent(new AccountDeleted(userId, user.getRole(), adminId, Instant.now()));
        codes.deleteByEmail(user.getEmail());
        users.delete(user);
        users.flush();   // the row goes now, so a constraint that still points at it fails here, inside the transaction
        auditLog.record(adminId, "USER_DELETED", "user:" + userId, Map.of("role", user.getRole().name()));
        log.info("Admin {} deleted {} account {}", adminId, user.getRole(), userId);
    }
}
