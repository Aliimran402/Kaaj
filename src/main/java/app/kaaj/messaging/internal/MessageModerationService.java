package app.kaaj.messaging.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.messaging.internal.ConversationStore.Conversation;
import app.kaaj.messaging.internal.ConversationStore.Message;
import app.kaaj.trust.MessageModeration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: chat messages as moderation (M3-6, the {@code trust} module) sees them when someone reports one: the message
 * with its two people and the messages before it, and removing it. A removed message keeps its text in the database
 * for the case, but both people see "removed by Kaaj", and their open chats reload at once.
 */
@Service
@Transactional
class MessageModerationService implements MessageModeration {

    private final ConversationStore conversations;
    private final LiveEvents live;

    MessageModerationService(ConversationStore conversations, LiveEvents live) {
        this.conversations = conversations;
        this.live = live;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ReportedMessage> find(UUID messageId) {
        return conversations.findMessage(messageId).flatMap(message -> conversations.find(message.conversationId())
                .map(conversation -> reported(message, conversation)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportedMessage> before(UUID messageId, int limit) {
        Optional<Message> message = conversations.findMessage(messageId);
        if (message.isEmpty() || limit <= 0) return List.of();
        Conversation conversation = conversations.find(message.get().conversationId()).orElse(null);
        if (conversation == null) return List.of();
        List<ReportedMessage> earlier = new ArrayList<>(conversations
                .messages(conversation.id(), message.get().createdAt(), message.get().id(), limit).stream()
                .map(each -> reported(each, conversation)).toList());
        Collections.reverse(earlier);   // the store answers newest first
        return earlier;
    }

    @Override
    public boolean remove(UUID messageId) {
        Optional<Message> message = conversations.findMessage(messageId);
        if (message.isEmpty() || !conversations.removeMessage(messageId, Instant.now())) return false;
        conversations.find(message.get().conversationId()).ifPresent(conversation -> {
            Map<String, String> event = Map.of("conversationId", conversation.id().toString());
            live.push(conversation.employerUserId(), "message", event);
            live.push(conversation.seekerUserId(), "message", event);
        });
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> idsInConversationsOf(UUID userId) {
        return conversations.messageIdsInConversationsOf(userId);
    }

    private static ReportedMessage reported(Message message, Conversation conversation) {
        return new ReportedMessage(message.id(), conversation.id(), conversation.jobId(), message.senderUserId(),
                conversation.other(message.senderUserId()), message.body(), message.masked(), message.removed(),
                message.createdAt());
    }
}
