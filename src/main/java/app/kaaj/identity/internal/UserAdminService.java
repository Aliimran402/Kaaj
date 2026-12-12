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
import app.kaaj.identity.AuditLog;
import app.kaaj.identity.Role;
import app.kaaj.identity.UserAdmin;
import app.kaaj.identity.UserStatus;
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
 * Model: an admin's work on accounts, each change with an audit entry.
 * <ul>
 *   <li>The users page: the list of job seeker and employer accounts, and deleting one of them with everything it
 *       owns. Admin accounts are never listed or deleted here.</li>
 *   <li>{@link UserAdmin}: suspending and reactivating accounts, from the moderation case queue (M3-6).</li>
 * </ul>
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

    UserAdminService(AppUserRepository users, EmailCodeRepository codes, UserStatusCache statuses, AuditLog audit,
                     EmailBlocks blocks, ApplicationEventPublisher events) {
        this.users = users;
        this.codes = codes;
        this.statuses = statuses;
        this.audit = audit;
        this.blocks = blocks;
        this.events = events;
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
