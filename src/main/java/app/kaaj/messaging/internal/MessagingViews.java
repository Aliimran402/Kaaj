package app.kaaj.messaging.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.messaging.internal.ChatService.Thread;
import app.kaaj.messaging.internal.ConversationStore.Listed;
import app.kaaj.messaging.internal.ConversationStore.Message;
import app.kaaj.messaging.internal.NotificationStore.Notification;
import app.kaaj.messaging.internal.NotificationStore.Type;

/** View: the JSON the messaging module sends. Never a phone number: the other person is a name and a role. */
final class MessagingViews {
    private MessagingViews() {}

    /**
     * One conversation. {@code open}: messages can be sent (shortlisted, interviewed or hired); otherwise it is only
     * readable. {@code lastMessage}, {@code lastMine}, {@code lastAt} and {@code unread} are filled in the list only.
     */
    record ConversationView(UUID id, UUID applicationId, UUID jobId, String jobTitleBn, String jobTitleEn,
                            String otherName, String otherRole, ApplicationStatus status, boolean open,
                            String lastMessage, boolean lastMine, Instant lastAt, int unread) {
        static ConversationView of(Thread thread, UUID me) {
            Listed listed = thread.listed();
            return new ConversationView(thread.conversation().id(), thread.conversation().applicationId(),
                    thread.conversation().jobId(), thread.jobTitleBn(), thread.jobTitleEn(), thread.otherName(),
                    thread.otherIsEmployer() ? "EMPLOYER" : "SEEKER", thread.status(), thread.open(),
                    listed == null ? null : listed.lastBody(),
                    listed != null && me.equals(listed.lastSender()),
                    listed == null ? thread.conversation().lastMessageAt() : listed.lastAt(),
                    listed == null ? 0 : listed.unread());
        }
    }

    /** {@code masked}: a phone number, e-mail address or chat-app name in it was replaced by "…". */
    /**
     * One message. {@code removed}: an admin removed it after a report (M3-6): its text isn't sent ({@code body} is
     * empty), and both people see "removed by Kaaj".
     */
    record MessageView(UUID id, String body, boolean mine, boolean masked, Instant at, boolean removed) {
        static MessageView of(Message message, UUID me) {
            return new MessageView(message.id(), message.removed() ? "" : message.body(),
                    me.equals(message.senderUserId()), message.masked(), message.createdAt(), message.removed());
        }
    }

    /** A page of messages, oldest first; {@code olderCursor} loads the ones before, null when there are none. */
    record MessagesView(List<MessageView> items, String olderCursor) {}

    /** {@code params} are values (names, titles, a status, a count) the web app puts into a sentence in its language. */
    record NotificationView(UUID id, Type type, Map<String, Object> params, String link, boolean read, Instant at) {
        static NotificationView of(Notification notification) {
            return new NotificationView(notification.id(), notification.type(), notification.params(),
                    notification.link(), notification.readAt() != null, notification.updatedAt());
        }
    }

    /** For the header badges: unread notifications and conversations with unread messages. */
    record UnreadView(int notifications, int messages) {}
}
