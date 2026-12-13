package app.kaaj.messaging.internal;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Model: the open pages of signed-in people, each a Server-Sent Events stream, so a new message or notification reaches
 * them at once. Only a small "something changed" event is sent (which conversation); the page then asks the API, with
 * the usual checks. Kept in this server's memory: a page that loses its stream reconnects by itself (EventSource), and
 * the web app also checks every 30 seconds.
 */
@Component
class LiveEvents {
    static final Duration STREAM_TIME = Duration.ofMinutes(30);
    /** Pages (tabs) per person; an older stream is closed when a new one would pass this. */
    static final int PER_PERSON = 5;

    private final Map<UUID, Set<SseEmitter>> open = new ConcurrentHashMap<>();

    /** A new stream for this person's page. */
    SseEmitter subscribe(UUID userId) {
        SseEmitter emitter = new SseEmitter(STREAM_TIME.toMillis());
        Set<SseEmitter> mine = open.computeIfAbsent(userId, id -> new CopyOnWriteArraySet<>());
        if (mine.size() >= PER_PERSON) {
            SseEmitter oldest = mine.iterator().next();
            mine.remove(oldest);
            oldest.complete();
        }
        mine.add(emitter);
        Runnable forget = () -> forget(userId, emitter);
        emitter.onCompletion(forget);
        emitter.onTimeout(() -> {   // ends quietly; EventSource opens a new stream by itself
            forget.run();
            emitter.complete();
        });
        emitter.onError(error -> forget.run());
        send(userId, emitter, "ready", Map.of());
        return emitter;
    }

    /** Tells the person's open pages that something changed, once the current transaction has committed. */
    void push(UUID userId, String event, Map<String, ?> data) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    pushNow(userId, event, data);
                }
            });
        } else {
            pushNow(userId, event, data);
        }
    }

    int openStreams(UUID userId) {
        return open.getOrDefault(userId, Set.of()).size();
    }

    /** A comment every 25 seconds keeps proxies from closing a quiet stream and finds pages that went away. */
    @Scheduled(fixedDelay = 25_000)
    void keepAlive() {
        open.forEach((userId, emitters) -> emitters.forEach(emitter -> {
            try {
                emitter.send(SseEmitter.event().comment("still here"));
            } catch (IOException | IllegalStateException gone) {
                forget(userId, emitter);
            }
        }));
    }

    private void pushNow(UUID userId, String event, Map<String, ?> data) {
        for (SseEmitter emitter : open.getOrDefault(userId, Set.of())) send(userId, emitter, event, data);
    }

    private void send(UUID userId, SseEmitter emitter, String event, Map<String, ?> data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException gone) {
            forget(userId, emitter);
        }
    }

    private void forget(UUID userId, SseEmitter emitter) {
        Set<SseEmitter> mine = open.get(userId);
        if (mine == null) return;
        mine.remove(emitter);
        if (mine.isEmpty()) open.remove(userId, mine);
    }
}
