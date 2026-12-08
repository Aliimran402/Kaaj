package app.kaaj.credential.internal;

import app.kaaj.identity.AccountDeleted;
import app.kaaj.identity.Role;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** When an admin deletes a job seeker's account, their licences, certificates and photos go too, in the same transaction. */
@Component
class AccountDeletedDocumentsListener {

    private final DocumentService documents;

    AccountDeletedDocumentsListener(DocumentService documents) {
        this.documents = documents;
    }

    @EventListener
    void on(AccountDeleted event) {
        if (event.role() == Role.SEEKER) documents.deleteAllOf(event.userId());
    }
}
