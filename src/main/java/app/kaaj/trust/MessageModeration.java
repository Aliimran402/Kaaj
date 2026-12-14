package app.kaaj.trust;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * What moderation needs of chat messages (M3-4) when someone reports one: the message and the ones before it, and
 * removing it. The messaging module implements this (it already depends on {@code trust}, for
 * {@link JobRemovedAsScam}), so {@code trust} never depends on {@code messaging}.
 */
public interface MessageModeration {

    /** The message, removed or not; empty if it no longer exists (its conversation went with an account). */
    Optional<ReportedMessage> find(UUID messageId);

    /** Up to {@code limit} messages of the same conversation just before this one, oldest first, for the moderator. */
    List<ReportedMessage> before(UUID messageId, int limit);

    /**
     * Hides the message from both people ("removed by Kaaj"), and tells their open pages. False if it no longer exists
     * or was already removed.
     */
    boolean remove(UUID messageId);

    /**
     * Every message in the conversations this person takes part in, sent or received: they go when the account is
     * deleted (with the applications and posts the conversations belong to), so the cases about them go too.
     */
    List<UUID> idsInConversationsOf(UUID userId);

    /** A message and its two people. */
    record ReportedMessage(UUID id, UUID conversationId, UUID jobId, UUID senderUserId, UUID recipientUserId,
                           String body, boolean masked, boolean removed, Instant createdAt) {}
}
