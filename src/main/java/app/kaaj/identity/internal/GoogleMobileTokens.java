package app.kaaj.identity.internal;

import app.kaaj.shared.ApiException;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.util.WebUtils;

@Service
class GoogleMobileTokens {
    record Challenge(String clientId, String nonce) {}
    private record Pending(String nonce, Instant expires) implements java.io.Serializable {}
    private static final String PENDING = GoogleMobileTokens.class.getName() + ".nonce";
    private final String clientId;
    private final JwtDecoder decoder;

    GoogleMobileTokens(Environment env, @Qualifier("googleIdTokenDecoder") JwtDecoder decoder) {
        this.clientId = GoogleWebClient.clientId(env);
        this.decoder = decoder;
    }

    Challenge begin(HttpSession session) {
        if (!GoogleWebClient.validId(clientId)) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "auth.google.unavailable");
        String nonce = UUID.randomUUID().toString();
        synchronized (WebUtils.getSessionMutex(session)) {
            session.setAttribute(PENDING, new Pending(nonce, Instant.now().plusSeconds(300)));
        }
        return new Challenge(clientId, nonce);
    }

    GoogleIdentity verify(String token, HttpSession session) {
        if (session == null || !(session.getAttribute(PENDING) instanceof Pending)) throw invalid();
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (BadJwtException e) {
            throw invalid();
        } catch (JwtException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "auth.google.unavailable");
        }
        String issuer = jwt.getClaimAsString("iss");
        if (!("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer))
                || !java.util.List.of(clientId).equals(jwt.getAudience()) || jwt.getExpiresAt() == null
                || !jwt.getExpiresAt().isAfter(Instant.now())) throw invalid();
        synchronized (WebUtils.getSessionMutex(session)) {
            if (!(session.getAttribute(PENDING) instanceof Pending challenge) || !challenge.expires().isAfter(Instant.now())
                    || !challenge.nonce().equals(jwt.getClaimAsString("nonce"))) throw invalid();
            session.removeAttribute(PENDING);
        }
        return new GoogleIdentity(jwt.getSubject(), jwt.getClaimAsString("email"),
                Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")), jwt.getClaimAsString("hd"));
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "auth.google.invalid");
    }
}
