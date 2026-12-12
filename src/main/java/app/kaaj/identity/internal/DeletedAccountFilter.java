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
 * Signs out a session whose account an admin has deleted. The session keeps the signed-in account ({@link KaajUser}),
 * so without this check a deleted job seeker or employer could go on using the API until the session expired. The
 * request then continues as a guest: pages that need an account answer 401. One primary-key lookup per API request
 * from a signed-in user. Created by {@link SecurityConfig}, not a bean, so it runs only inside the security chain.
 */
final class DeletedAccountFilter extends OncePerRequestFilter {
    private final AppUserRepository users;

    DeletedAccountFilter(AppUserRepository users) {
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof KaajUser user && !users.existsById(user.id())) {
            HttpSession session = request.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
        }
        chain.doFilter(request, response);
    }
}
