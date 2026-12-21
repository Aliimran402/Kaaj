package app.kaaj.identity.internal;

import java.io.IOException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import java.util.Map;
import java.util.UUID;

import app.kaaj.identity.Role;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.CacheControl;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import app.kaaj.identity.UserStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    record RegisterRequest(@NotBlank @Email String email,
                           @NotBlank @Size(min = 8, max = 64) String password,
                           @NotNull Role role) {}
    record VerifyRequest(@NotBlank @Email String email, @NotBlank @Pattern(regexp = "\\d{6}") String code) {}
    record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    record EmailRequest(@NotBlank @Email String email) {}
    record MeResponse(UUID id, String email, Role role, String locale, UserStatus status) {
        static MeResponse of(AppUser u) {
            return new MeResponse(u.getId(), u.getEmail(), u.getRole(), u.getLocale(), u.getStatus());
        }
    }

    private final AuthService auth;
    private final GoogleMobileTokens googleTokens;
    private final ObjectProvider<ClientRegistrationRepository> registrations;
    private final SessionSignIn sessions;
    private final LoginLimit loginLimit;

    AuthController(AuthService auth, SessionSignIn sessions, LoginLimit loginLimit,
                   GoogleMobileTokens googleTokens, ObjectProvider<ClientRegistrationRepository> registrations) {
        this.auth = auth;
        this.googleTokens = googleTokens;
        this.registrations = registrations;
        this.sessions = sessions;
        this.loginLimit = loginLimit;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> register(@Valid @RequestBody RegisterRequest body) {
        auth.register(body.email(), body.password(), body.role());
        return Map.of("status", "CODE_SENT");
    }

    @PostMapping("/verify-email")
    MeResponse verify(@Valid @RequestBody VerifyRequest body, HttpServletRequest req, HttpServletResponse res) {
        AppUser user = auth.verifyEmail(body.email(), body.code());
        sessions.signIn(user, req, res);
        return MeResponse.of(user);
    }

    @PostMapping("/resend-code")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> resend(@Valid @RequestBody EmailRequest body) {
        auth.resendCode(body.email());
        return Map.of("status", "CODE_SENT");
    }

    @PostMapping("/login")
    MeResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest req, HttpServletResponse res) {
        String normalized = AuthService.normalize(body.email());
        String ip = req.getRemoteAddr();
        loginLimit.check(normalized, ip);
        AppUser user;
        try {
            user = auth.login(body.email(), body.password());
        } catch (app.kaaj.shared.ApiException ex) {
            if ("auth.login.failed".equals(ex.code())) loginLimit.recordFailure(normalized, ip);
            throw ex;
        }
        loginLimit.clearEmail(normalized);
        sessions.signIn(user, req, res);
        return MeResponse.of(user);
    }

    record GoogleTokenRequest(@NotBlank @Size(max = 16384) String idToken, Role role) {}

    @PostMapping("google/challenge")
    ResponseEntity<GoogleMobileTokens.Challenge> googleChallenge(HttpServletRequest req) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(googleTokens.begin(req.getSession()));
    }

    @PostMapping("google/token")
    MeResponse googleToken(@Valid @RequestBody GoogleTokenRequest body, HttpServletRequest req, HttpServletResponse res) {
        return finishGoogle(googleTokens.verify(body.idToken(), req.getSession(false)), body.role(), req, res);
    }

    MeResponse finishGoogle(GoogleIdentity identity, Role role, HttpServletRequest req, HttpServletResponse res) {
        var user = auth.signInWithGoogle(identity, role);
        sessions.signIn(user, req, res);
        return MeResponse.of(user);
    }

    @GetMapping("google")
    void google(@RequestParam(required = false) Role role, HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (registrations.getIfAvailable() == null) {
            res.sendRedirect("/login?error=auth.google.unavailable");
            return;
        }
        if (role == Role.ADMIN) {
            res.sendRedirect("/login?error=auth.google.choose-role");
            return;
        }
        req.getSession().setAttribute(GoogleLoginSuccessHandler.ROLE_ATTRIBUTE, role);
        res.sendRedirect("/oauth2/authorization/google");
    }

    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void csrf(CsrfToken csrf) { csrf.getToken(); }
}
