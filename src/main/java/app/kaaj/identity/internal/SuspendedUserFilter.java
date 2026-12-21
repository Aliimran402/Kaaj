package app.kaaj.identity.internal;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import app.kaaj.identity.KaajUser;
import app.kaaj.shared.Json;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.MessageSource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ends the session of a user who was suspended after signing in (M3-6): their next request gets 403
 * {@code auth.suspended} and they are signed out. Likewise when an admin changed their role (job seeker ↔ employer):
 * the session still holds the old one, so their next request gets 401 {@code auth.role-changed} and they sign in again
 * with the new role. Added to the security chain in {@link SecurityConfig}, not a component, so it doesn't also run as a
 * plain servlet filter.
 */
class SuspendedUserFilter extends OncePerRequestFilter {

    private final UserStatusCache statuses;
    private final MessageSource messages;

    SuspendedUserFilter(UserStatusCache statuses, MessageSource messages) {
        this.statuses = statuses;
        this.messages = messages;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof KaajUser user) {
            if (!statuses.isActive(user.id())) {
                signOut(request, response, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                        "auth.suspended", "This account is suspended.");
                return;
            }
            if (statuses.roleOf(user.id()) != user.role()) {
                signOut(request, response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                        "auth.role-changed", "An admin changed your account type. Sign in again.");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private void signOut(HttpServletRequest request, HttpServletResponse response,
                         int status, String title, String code, String fallback) throws IOException {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        Locale locale = request.getLocale() == null ? Locale.ENGLISH : request.getLocale();
        String detail = messages.getMessage(code, null, fallback, locale);
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "about:blank");
        problem.put("title", title);
        problem.put("status", status);
        problem.put("code", code);
        problem.put("detail", detail);
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(Json.object(problem));
    }
}
