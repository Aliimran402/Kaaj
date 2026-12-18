package app.kaaj.trust.internal;

import app.kaaj.identity.CurrentUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Private advice for an external offer. No report, account decision, stored message or upload. */
@RestController
@RequestMapping("/api/v1/seeker/offer-check")
class OfferCheckController {
    record Settings(boolean aiEnabled, int maxLength) {}
    record Request(String text, OfferAnalysis.Answer answer, Boolean useAi) {}

    private final CurrentUser user;
    private final OfferCheckService service;

    OfferCheckController(CurrentUser user, OfferCheckService service) {
        this.user = user;
        this.service = service;
    }

    @GetMapping("/settings")
    Settings settings() {
        return new Settings(service.aiEnabled(), OfferCheckService.MAX_LENGTH);
    }

    @PostMapping
    OfferAnalysis.Result check(@RequestBody Request request) {
        return service.check(user.id(), request.text(), request.answer(), Boolean.TRUE.equals(request.useAi()));
    }
}
