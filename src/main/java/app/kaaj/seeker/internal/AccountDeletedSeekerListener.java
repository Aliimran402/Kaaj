package app.kaaj.seeker.internal;

import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.Role;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** When an admin deletes a job seeker's account, their profile and photo go too, in the same transaction. */
@Component
class AccountDeletedSeekerListener {

    private final SeekerProfileService profiles;

    AccountDeletedSeekerListener(SeekerProfileService profiles) {
        this.profiles = profiles;
    }

    @EventListener
    void on(AccountDeleted event) {
        if (event.role() == Role.SEEKER) profiles.deleteAllOf(event.userId());
    }
}
