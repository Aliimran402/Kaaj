package app.kaaj.identity.internal;

import java.io.IOException;

import app.kaaj.identity.KaajUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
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

    private static final String SUSPENDED = """
            {"type":"about:blank","title":"Forbidden","status":403,"code":"auth.suspended",\
            "detail":"This account is suspended."}""";
    private static final String ROLE_CHANGED = """
            {"type":"about:blank","title":"Unauthorized","status":401,"code":"auth.role-changed",\
            "detail":"An admin changed your account type. Sign in again."}""";

    private final UserStatusCache statuses;

    SuspendedUserFilter(UserStatusCache statuses) {
        this.statuses = statuses;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof KaajUser user) {
            if (!statuses.isActive(user.id())) {
                signOut(request, response, HttpServletResponse.SC_FORBIDDEN, SUSPENDED);
                return;
            }
            if (statuses.roleOf(user.id()) != user.role()) {
                signOut(request, response, HttpServletResponse.SC_UNAUTHORIZED, ROLE_CHANGED);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static void signOut(HttpServletRequest request, HttpServletResponse response, int status, String body)
            throws IOException {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(body);
    }
}
