package app.kaaj.messaging.internal;

import app.kaaj.identity.CurrentUser;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Controller: the signed-in page's live stream (Server-Sent Events). It carries only "something changed" events
 * ({@code notification}, {@code message}); the page then reloads what changed through the normal API.
 */
@RestController
class LiveEventsController {

    private final LiveEvents live;
    private final CurrentUser currentUser;

    LiveEventsController(LiveEvents live, CurrentUser currentUser) {
        this.live = live;
        this.currentUser = currentUser;
    }

    @GetMapping(path = "/api/v1/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter events() {
        return live.subscribe(currentUser.id());
    }
}
