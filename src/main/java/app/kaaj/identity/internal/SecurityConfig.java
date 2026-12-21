package app.kaaj.identity.internal;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;

@Configuration
class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, GoogleLoginSuccessHandler googleSuccess,
                                    ObjectProvider<ClientRegistrationRepository> registrations,
                                    UserStatusCache statuses, MessageSource messages) throws Exception {
        http
            // A deleted account's session ends at its next API request (the admin users page deletes accounts).
            // Keep it before the suspended-user filter (filters at one position run in the order added): a deleted
            // account is signed out as unknown, never told it is suspended.
            .addFilterAfter(new DeletedAccountFilter(statuses), SecurityContextHolderFilter.class)
            // A user suspended after signing in (M3-6) is signed out on their next request, before any controller runs.
            .addFilterAfter(new SuspendedUserFilter(statuses, messages), SecurityContextHolderFilter.class)
            .csrf(csrf -> csrf.spa())   // XSRF-TOKEN cookie -> X-XSRF-TOKEN header
            // The admin verification page shows an uploaded PDF in a frame from this same site (never another one).
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/v1/health").permitAll()
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/v1/employer/**").hasRole("EMPLOYER")
                .requestMatchers("/api/v1/seeker/**").hasRole("SEEKER")
                .requestMatchers(HttpMethod.POST, "/api/v1/jobs/interpret").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/jobs/**", "/api/v1/taxonomy/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/businesses/*/reviews", "/api/v1/reviews/latest").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())   // web app, Swagger UI, OAuth2 endpoints
            .logout(logout -> logout
                .logoutUrl("/api/v1/auth/logout")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));  // 401, not a redirect
        if (registrations.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth.loginPage("/login").failureUrl("/login?error=auth.google.invalid").successHandler(googleSuccess));
        }
        return http.build();
    }
}
