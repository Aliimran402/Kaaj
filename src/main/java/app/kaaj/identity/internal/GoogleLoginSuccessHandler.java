package app.kaaj.identity.internal;

import app.kaaj.identity.Role;
import app.kaaj.shared.ApiException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

@Component
class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {
    static final String ROLE_ATTRIBUTE = "kaaj.google.signupRole";
    private final AuthController auth;
    private final String successUrl;
    private final String loginUrl;

    GoogleLoginSuccessHandler(AuthController auth, @Value("${kaaj.web.after-login-url:/}") String successUrl,
                              @Value("${kaaj.web.login-url:/login}") String loginUrl) {
        this.auth = auth;
        this.successUrl = successUrl;
        this.loginUrl = loginUrl;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest req, HttpServletResponse res, Authentication authentication)
            throws IOException {
        var token = ((OidcUser) authentication.getPrincipal()).getIdToken();
        var identity = new GoogleIdentity(token.getSubject(), token.getEmail(), Boolean.TRUE.equals(token.getEmailVerified()),
                token.getClaimAsString("hd"));
        var session = req.getSession();
        Role role = (Role) session.getAttribute(ROLE_ATTRIBUTE);
        session.removeAttribute(ROLE_ATTRIBUTE);
        try {
            auth.finishGoogle(identity, role, req, res);
            res.sendRedirect(successUrl);
        } catch (ApiException e) {
            SecurityContextHolder.clearContext();
            session.invalidate();
            res.sendRedirect(failureUrl(loginUrl, e));
        } catch (RuntimeException e) {
            SecurityContextHolder.clearContext();
            session.invalidate();
            throw e;
        }
    }

    /**
     * {@code /login?error=<message key>}; for {@code auth.email.blocked} also {@code &wait=<seconds left>}, so the login
     * page can say "Try again after 12 minutes" (EmailBlocks puts the seconds in the exception's second argument).
     */
    static String failureUrl(String loginUrl, ApiException e) {
        String url = loginUrl + "?error=" + e.code();
        if ("auth.email.blocked".equals(e.code()) && e.args().length > 1 && e.args()[1] instanceof Long seconds) {
            url += "&wait=" + seconds;
        }
        return url;
    }
}
