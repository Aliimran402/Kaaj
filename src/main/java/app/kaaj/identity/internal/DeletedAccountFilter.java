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
 * Signs out a session whose account an admin has deleted. Uses {@link UserStatusCache} (evicted immediately on deletion
 * by {@link UserAdminService}) so authenticated API calls don't trigger an uncached DB lookup per request. The request
 * then continues as a guest: pages that need an account answer 401.
 */
final class DeletedAccountFilter extends OncePerRequestFilter {
    private final UserStatusCache statuses;

    DeletedAccountFilter(UserStatusCache statuses) {
        this.statuses = statuses;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof KaajUser user && !statuses.exists(user.id())) {
            HttpSession session = request.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
        }
        chain.doFilter(request, response);
    }
}
