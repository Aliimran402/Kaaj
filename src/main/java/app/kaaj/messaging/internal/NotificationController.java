package app.kaaj.messaging.internal;

import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.messaging.internal.MessagingViews.NotificationView;
import app.kaaj.messaging.internal.MessagingViews.UnreadView;
import app.kaaj.shared.CursorPage;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Controller: the signed-in person's notifications, and the unread counts for the header. */
@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    private final NotificationService notifications;
    private final ChatService chat;
    private final CurrentUser currentUser;

    NotificationController(NotificationService notifications, ChatService chat, CurrentUser currentUser) {
        this.notifications = notifications;
        this.chat = chat;
        this.currentUser = currentUser;
    }

    /** The latest first, 20 at a time. */
    @GetMapping
    CursorPage<NotificationView> mine(@RequestParam(required = false) String cursor) {
        return notifications.list(currentUser.id(), cursor).map(NotificationView::of);
    }

    @GetMapping("/unread-count")
    UnreadView unread() {
        UUID me = currentUser.id();
        return new UnreadView(notifications.unread(me), chat.unread(me));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable UUID id) {
        notifications.read(currentUser.id(), id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll() {
        notifications.readAll(currentUser.id());
    }
}
