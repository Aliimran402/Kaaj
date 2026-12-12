package app.kaaj.employer.internal;

import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.Role;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * When an admin deletes an employer's account, their business profile and its document go, in the same transaction,
 * after the job module ({@code @Order(1)}) has deleted the posts that point to the profile.
 */
@Component
class AccountDeletedEmployerListener {

    private final EmployerProfileService profiles;

    AccountDeletedEmployerListener(EmployerProfileService profiles) {
        this.profiles = profiles;
    }

    @EventListener
    @Order(2)
    void on(AccountDeleted event) {
        if (event.role() == Role.EMPLOYER) profiles.deleteAllOf(event.userId());
    }
}
