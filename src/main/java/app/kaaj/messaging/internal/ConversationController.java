package app.kaaj.messaging.internal;

import java.util.List;
import java.util.UUID;

import app.kaaj.identity.CurrentUser;
import app.kaaj.identity.Role;
import app.kaaj.messaging.internal.MessagingViews.ConversationView;
import app.kaaj.messaging.internal.MessagingViews.MessageView;
import app.kaaj.messaging.internal.MessagingViews.MessagesView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller: chat. Any signed-in account reaches /api/v1/** (SecurityConfig); a conversation answers only its own
 * employer and job seeker, anyone else gets 404 chat.not-found.
 */
@RestController
@RequestMapping("/api/v1/conversations")
class ConversationController {

    record OpenRequest(@NotNull UUID applicationId) {}

    /** The length is checked in ChatService, so the error names the limit in the reader's language. */
    record SendRequest(String body) {}

    private final ChatService chat;
    private final CurrentUser currentUser;

    ConversationController(ChatService chat, CurrentUser currentUser) {
        this.chat = chat;
        this.currentUser = currentUser;
    }

    /** My conversations, the latest message first. */
    @GetMapping
    List<ConversationView> mine() {
        UUID me = currentUser.id();
        return chat.list(me).stream().map(thread -> ConversationView.of(thread, me)).toList();
    }

    /** The application's conversation, made now if needed: 409 chat.not-open before the shortlist, 404 if not theirs. */
    @PostMapping
    ConversationView open(@Valid @RequestBody OpenRequest body) {
        UUID me = currentUser.id();
        return ConversationView.of(chat.open(me, currentUser.has(Role.EMPLOYER), body.applicationId()), me);
    }

    @GetMapping("/{id}")
    ConversationView one(@PathVariable UUID id) {
        UUID me = currentUser.id();
        return ConversationView.of(chat.one(me, id), me);
    }

    /** The latest messages, oldest first; ?cursor= the olderCursor of the page before, for older ones. */
    @GetMapping("/{id}/messages")
    MessagesView messages(@PathVariable UUID id, @RequestParam(required = false) String cursor) {
        UUID me = currentUser.id();
        ChatService.Messages page = chat.messages(me, id, cursor);
        return new MessagesView(page.items().stream().map(message -> MessageView.of(message, me)).toList(),
                page.olderCursor());
    }

    /** Sends a message with contacts hidden: 409 chat.closed after "not selected" or a withdrawal. */
    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    MessageView send(@PathVariable UUID id, @RequestBody SendRequest body) {
        UUID me = currentUser.id();
        return MessageView.of(chat.send(me, id, body.body()), me);
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable UUID id) {
        chat.read(currentUser.id(), id);
    }
}
