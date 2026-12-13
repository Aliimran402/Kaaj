package app.kaaj.messaging.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.messaging.internal.NotificationStore.Notification;
import app.kaaj.messaging.internal.NotificationStore.Type;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.CursorPage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Model: a person's notifications: adding them (and telling their open pages), listing and reading them. */
@Service
@Transactional
class NotificationService {
    static final int PAGE_SIZE = 20;

    private final NotificationStore store;
    private final LiveEvents live;

    NotificationService(NotificationStore store, LiveEvents live) {
        this.store = store;
        this.live = live;
    }

    void notify(UUID userId, Type type, Map<String, ?> params, String link) {
        store.add(userId, type, params, link);
        live.push(userId, "notification", Map.of("type", type.name()));
    }

    /** One unread notification per group (a conversation, a post's applicants): a new one updates it. */
    void notifyGrouped(UUID userId, Type type, Map<String, ?> params, String link, String groupKey) {
        store.addOrBump(userId, type, params, link, groupKey);
        live.push(userId, "notification", Map.of("type", type.name()));
    }

    /** Once per group ever (a job match): nothing if this person already had one. */
    void notifyOnce(UUID userId, Type type, Map<String, ?> params, String link, String groupKey) {
        if (store.addOnce(userId, type, params, link, groupKey)) {
            live.push(userId, "notification", Map.of("type", type.name()));
        }
    }

    @Transactional(readOnly = true)
    CursorPage<Notification> list(UUID userId, String cursor) {
        Cursor after = cursor == null || cursor.isBlank() ? null : Cursor.decode(cursor);
        List<Notification> found = store.page(userId, after == null ? null : after.at(), after == null ? null : after.id(),
                PAGE_SIZE + 1);
        if (found.size() <= PAGE_SIZE) return new CursorPage<>(found, null);
        List<Notification> items = new ArrayList<>(found.subList(0, PAGE_SIZE));
        Notification last = items.getLast();
        return new CursorPage<>(items, new Cursor(last.updatedAt(), last.id()).encode());
    }

    @Transactional(readOnly = true)
    int unread(UUID userId) {
        return store.unread(userId);
    }

    void read(UUID userId, UUID notificationId) {
        if (!store.markRead(userId, notificationId) && !store.exists(userId, notificationId)) {
            throw ApiException.notFound("notification.not-found");
        }
        live.push(userId, "notification", Map.of("read", true));   // the person's other tabs update their count
    }

    int readAll(UUID userId) {
        int read = store.markAllRead(userId);
        live.push(userId, "notification", Map.of("read", true));
        return read;
    }

    /** Opening a conversation reads its message notification too. */
    void readGroup(UUID userId, String groupKey) {
        store.markGroupRead(userId, groupKey);
    }
}
