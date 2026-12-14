package app.kaaj.identity.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.AccountReactivated;
import app.kaaj.identity.AccountSuspended;
import app.kaaj.identity.AuditLog;
import app.kaaj.identity.Role;
import app.kaaj.identity.RoleBoundData;
import app.kaaj.identity.UserAdmin;
import app.kaaj.identity.UserStatus;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: an admin's work on accounts, each change with an audit entry.
 * <ul>
 *   <li>The users page: the list of job seeker and employer accounts; suspending and reactivating one, changing it
 *       between job seeker and employer, and deleting it with everything it owns. Each needs the admin's reason.
 *       Admin accounts are never listed or changed here.</li>
 *   <li>{@link UserAdmin}: suspending and reactivating accounts, also from the moderation case queue (M3-6).</li>
 * </ul>
 * Suspending publishes {@link AccountSuspended} and reactivating {@link AccountReactivated}, inside the transaction, so
 * the job module can take a suspended employer's posts offline and give them back.
 */
@Service
@Transactional
class UserAdminService implements UserAdmin {

    private static final Logger log = LoggerFactory.getLogger(UserAdminService.class);

    /** The roles an admin can see and delete on the users page. */
    static final Set<Role> MANAGED = EnumSet.of(Role.SEEKER, Role.EMPLOYER);

    /** A deletion's reason, in characters after trimming: long enough that another admin understands it later. */
    static final int REASON_MIN = 10;
    static final int REASON_MAX = 500;

    /** How long the deleted account's email can't make a new account: the admin chooses, 30 seconds to 1 day. */
    static final long BLOCK_MIN_SECONDS = 30;
    static final long BLOCK_MAX_SECONDS = EmailBlocks.MAX.toSeconds();

    private final AppUserRepository users;
    private final EmailCodeRepository codes;
    private final UserStatusCache statuses;
    private final AuditLog audit;
    private final EmailBlocks blocks;
    private final ApplicationEventPublisher events;
    private final ObjectProvider<RoleBoundData> roleData;

    UserAdminService(AppUserRepository users, EmailCodeRepository codes, UserStatusCache statuses, AuditLog audit,
                     EmailBlocks blocks, ApplicationEventPublisher events, ObjectProvider<RoleBoundData> roleData) {
        this.users = users;
        this.codes = codes;
        this.statuses = statuses;
        this.audit = audit;
        this.blocks = blocks;
        this.events = events;
        this.roleData = roleData;
    }

    // ---------------------------------------------------------------- the users page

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
     * keeps one row saying which admin deleted which account and role, and why ({@code reason}, required), without the
     * email. The reason is not written to the application log: an admin's free text may name people.
     * <p>
     * The email then can't make a new account for {@code blockSeconds} (required, 30 to 86,400): the same audit row
     * holds the block ({@link EmailBlocks}). After the commit the person gets an email with the reason and the block
     * ({@link DeletionNoticeMailer}).
     */
    void delete(UUID adminId, UUID userId, String reason, Long blockSeconds) {
        String why = checkedReason(reason);
        Duration blockedFor = checkedBlock(blockSeconds);
        AppUser user = users.lockById(userId).orElseThrow(() -> ApiException.notFound("admin.user.not-found"));
        if (!MANAGED.contains(user.getRole())) throw ApiException.forbidden("admin.user.protected");

        Instant now = Instant.now();
        Instant blockedUntil = now.plus(blockedFor);
        events.publishEvent(new AccountDeleted(userId, user.getRole(), adminId, now));
        codes.deleteByEmail(user.getEmail());
        users.delete(user);
        users.flush();   // the row goes now, so a constraint that still points at it fails here, inside the transaction
        statuses.forget(userId);
        audit.record(adminId, "USER_DELETED", "user:" + userId, Map.of(
                "role", user.getRole().name(),
                "reason", why,
                "blockSeconds", blockedFor.toSeconds(),
                "blockedUntil", blockedUntil.toString(),
                "emailKey", blocks.key(user.getEmail())));
        events.publishEvent(new AccountDeletionNotice(user.getEmail(), user.getRole(), why, blockedFor, blockedUntil));
        log.info("Admin {} deleted {} account {}; its email is blocked for {} s", adminId, user.getRole(), userId,
                blockedFor.toSeconds());
    }

    /**
     * Suspends ({@code SUSPENDED}) or reactivates ({@code ACTIVE}) a job seeker or employer from the users page. The
     * reason is required (10–500 characters, like a deletion's) and goes to the audit log. A suspended person's session
     * ends on their next request and they can't sign in; a suspended employer's posts go offline (see
     * {@link AccountSuspended}). Doing it twice changes nothing.
     */
    AppUser changeStatus(UUID adminId, UUID userId, UserStatus status, String reason) {
        String why = checkedReason(reason);
        if (status == null) throw ApiException.badRequest("admin.user.status");
        AppUser user = users.lockById(userId).orElseThrow(() -> ApiException.notFound("admin.user.not-found"));
        if (!MANAGED.contains(user.getRole())) throw ApiException.forbidden("admin.user.protected");
        if (status == UserStatus.SUSPENDED) suspend(userId, adminId, why);
        else reactivate(userId, adminId, why);
        return user;
    }

    /**
     * Changes a job seeker into an employer or the other way round, for someone who signed up as the wrong kind of
     * account. Only while the account has nothing of its current role ({@link RoleBoundData}: a profile, documents,
     * saved jobs, a business), else 409 {@code admin.user.role-has-data}. The reason is required and goes to the audit
     * log with both roles ({@code USER_ROLE_CHANGED}). The person's open session ends on their next request (401
     * {@code auth.role-changed}); they sign in again with the new role. Admin is never given or taken here.
     */
    AppUser changeRole(UUID adminId, UUID userId, Role role, String reason) {
        String why = checkedReason(reason);
        if (role == null || !MANAGED.contains(role)) throw ApiException.badRequest("admin.user.role");
        AppUser user = users.lockById(userId).orElseThrow(() -> ApiException.notFound("admin.user.not-found"));
        Role from = user.getRole();
        if (!MANAGED.contains(from)) throw ApiException.forbidden("admin.user.protected");
        if (from == role) throw ApiException.conflict("admin.user.role-same");
        List<String> held = roleData.orderedStream().flatMap(data -> data.heldBy(userId, from).stream()).toList();
        if (!held.isEmpty()) {
            log.info("Admin {} can't change account {} from {}: it has {}", adminId, userId, from, held);
            throw ApiException.conflict("admin.user.role-has-data");
        }
        user.changeRole(role);
        statuses.forget(userId);
        audit.record(adminId, "USER_ROLE_CHANGED", "user:" + userId,
                Map.of("from", from.name(), "to", role.name(), "reason", why));
        log.info("Admin {} changed account {} from {} to {}", adminId, userId, from, role);
        return user;
    }

    /** The block's length; 400 when it is missing or outside {@link #BLOCK_MIN_SECONDS}–{@link #BLOCK_MAX_SECONDS}. */
    static Duration checkedBlock(Long blockSeconds) {
        if (blockSeconds == null) throw ApiException.badRequest("admin.user.block-required");
        if (blockSeconds < BLOCK_MIN_SECONDS || blockSeconds > BLOCK_MAX_SECONDS) {
            throw ApiException.badRequest("admin.user.block-range");
        }
        return Duration.ofSeconds(blockSeconds);
    }

    /** The reason, trimmed; 400 when it is missing, shorter than {@link #REASON_MIN} or longer than {@link #REASON_MAX}. */
    static String checkedReason(String reason) {
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) throw ApiException.badRequest("admin.user.reason-required");
        if (why.length() < REASON_MIN) throw ApiException.badRequest("admin.user.reason-too-short", REASON_MIN);
        if (why.length() > REASON_MAX) throw ApiException.badRequest("admin.user.reason-too-long", REASON_MAX);
        return why;
    }

    // ---------------------------------------------------------------- moderation (M3-6)

    @Override
    public void suspend(UUID userId, UUID actorId, String reason) {
        if (userId.equals(actorId)) throw ApiException.badRequest("user.suspend-self");
        AppUser user = users.findById(userId).orElseThrow(() -> ApiException.notFound("user.not-found"));
        if (user.getRole() == Role.ADMIN) throw ApiException.badRequest("user.suspend-admin");
        if (user.isActive()) {
            user.changeStatus(UserStatus.SUSPENDED);
            audit.record(actorId, "USER_SUSPENDED", "user:" + userId, Map.of("reason", reason == null ? "" : reason));
            events.publishEvent(new AccountSuspended(userId, user.getRole(), actorId, Instant.now()));
        }
        statuses.forget(userId);
    }

    @Override
    public void reactivate(UUID userId, UUID actorId, String reason) {
        AppUser user = users.findById(userId).orElseThrow(() -> ApiException.notFound("user.not-found"));
        if (!user.isActive()) {
            user.changeStatus(UserStatus.ACTIVE);
            audit.record(actorId, "USER_REACTIVATED", "user:" + userId, Map.of("reason", reason == null ? "" : reason));
            events.publishEvent(new AccountReactivated(userId, user.getRole(), actorId, Instant.now()));
        }
        statuses.forget(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(UUID userId) {
        return users.findById(userId).map(AppUser::isActive).orElse(false);
    }
}
