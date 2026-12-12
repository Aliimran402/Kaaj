package app.kaaj.identity.internal;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import app.kaaj.identity.Role;
import app.kaaj.shared.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(noRollbackFor = ApiException.class)
class AuthService {
    private final AppUserRepository users;
    private final EmailCodeService codes;
    private final PasswordEncoder encoder;
    private final EmailBlocks blocks;

    AuthService(AppUserRepository users, EmailCodeService codes, PasswordEncoder encoder, EmailBlocks blocks) {
        this.users = users; this.codes = codes; this.encoder = encoder; this.blocks = blocks;
    }

    static String normalize(String email) { return email.trim().toLowerCase(Locale.ROOT); }

    /** The signed-in user's account (GET /me). */
    @Transactional(readOnly = true)
    AppUser account(UUID userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.unauthorized("auth.required"));
    }

    void register(String rawEmail, String password, Role role) {
        if (role == null || role == Role.ADMIN) throw ApiException.badRequest("auth.role.invalid");
        String email = normalize(rawEmail);
        codes.lockAddress(email);
        blocks.check(email);   // an admin deleted this email's account a short while ago: 403 auth.email.blocked
        Optional<AppUser> existing = users.findByEmail(email);
        if (existing.isPresent() && existing.get().isEmailVerified()) {
            return; // already registered: say nothing, so nobody learns which emails have accounts
        }
        try {
            codes.send(email, EmailCodeService.VERIFY_EMAIL);
        } catch (ApiException ex) {
            // The web client may reuse the previous code only for the same pending registration.
            if (ex.code().equals("auth.code.too-soon") && existing.isPresent()) {
                AppUser pending = existing.get();
                if (pending.getRole() != role || !encoder.matches(password, pending.getPasswordHash())) {
                    throw ApiException.tooMany("auth.code.retry-registration");
                }
            }
            throw ex;
        }
        AppUser user = existing.orElseGet(() -> AppUser.create(email, role));
        user.changePassword(encoder.encode(password));
        user.changeRole(role);
        users.save(user);
    }

    AppUser verifyEmail(String rawEmail, String code) {
        String email = normalize(rawEmail);
        codes.lockAddress(email);
        AppUser user = users.findByEmail(email).filter(u -> !u.isEmailVerified())
                .orElseThrow(() -> ApiException.badRequest("auth.code.invalid"));
        codes.verify(email, EmailCodeService.VERIFY_EMAIL, code);
        if (!user.isActive()) throw ApiException.forbidden("auth.suspended");
        user.markEmailVerified();
        return user;
    }

    void resendCode(String rawEmail) {
        String email = normalize(rawEmail);
        codes.lockAddress(email);
        users.findByEmail(email).filter(u -> !u.isEmailVerified())
                .ifPresent(u -> codes.send(email, EmailCodeService.VERIFY_EMAIL));
    }

    @Transactional(readOnly = true)
    AppUser login(String rawEmail, String password) {
        AppUser user = users.findByEmail(normalize(rawEmail)).orElse(null);
        if (user == null || user.getPasswordHash() == null || !encoder.matches(password, user.getPasswordHash())) {
            throw ApiException.unauthorized("auth.login.failed");
        }
        if (!user.isEmailVerified()) throw ApiException.forbidden("auth.login.unverified");
        if (!user.isActive()) throw ApiException.forbidden("auth.suspended");
        return user;
    }

    AppUser signInWithGoogle(GoogleIdentity identity, Role chosenRole) {
        if (identity.sub() == null || identity.sub().isBlank() || identity.email() == null || identity.email().isBlank()
                || !identity.verified()) throw ApiException.badRequest("auth.google.email-not-verified");
        if (chosenRole == Role.ADMIN) throw ApiException.badRequest("auth.google.choose-role");
        String email = normalize(identity.email());
        codes.lockAddress("google-sub:" + identity.sub());
        codes.lockAddress(email);
        var linked = users.findByGoogleSub(identity.sub());
        if (linked.isPresent()) {
            var user = linked.get();
            if (!user.isActive()) throw ApiException.forbidden("auth.suspended");
            return user;
        }
        if (!identity.authoritativeEmail()) throw ApiException.forbidden("auth.google.link");
        var user = users.findByEmail(email).orElse(null);
        if (user == null) blocks.check(email);   // an admin deleted this email's account a short while ago
        if (user != null) {
            if (!user.isActive()) throw ApiException.forbidden("auth.suspended");
            if (user.getGoogleSub() != null || user.getRole() == Role.ADMIN) throw ApiException.forbidden("auth.google.link");
        }
        if (user == null || !user.isEmailVerified()) {
            if (chosenRole == null) throw ApiException.badRequest("auth.google.choose-role");
            if (user == null) {
                user = AppUser.create(email, chosenRole);
            } else {
                user.changePassword(null);
                user.changeRole(chosenRole);
            }
        }
        user.linkGoogle(identity.sub());
        return users.save(user);
    }
}
