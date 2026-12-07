package app.kaaj.identity.internal;

import java.util.Locale;

record GoogleIdentity(String sub, String email, boolean verified, String hostedDomain) {
    // Google controls Gmail and verified Workspace mailboxes. Third-party addresses can change owners.
    boolean authoritativeEmail() {
        return verified && (email.toLowerCase(Locale.ROOT).endsWith("@gmail.com")
                || (hostedDomain != null && !hostedDomain.isBlank()));
    }
}
