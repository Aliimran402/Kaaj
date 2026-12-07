package app.kaaj.identity.internal;

import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.*;

@Configuration(proxyBeanMethods = false)
class GoogleWebClient {
    static String clientId(Environment env) {
        return env.getProperty("spring.security.oauth2.client.registration.google.client-id",
                env.getProperty("GOOGLE_CLIENT_ID", "")).trim();
    }

    private static String clientSecret(Environment env) {
        return env.getProperty("spring.security.oauth2.client.registration.google.client-secret",
                env.getProperty("GOOGLE_CLIENT_SECRET", "")).trim();
    }

    static boolean validId(String id) {
        return id.matches("[0-9]+(?:-[A-Za-z0-9_-]+)?\\.apps\\.googleusercontent\\.com");
    }

    static class Configured implements Condition {
        public boolean matches(ConditionContext ctx, AnnotatedTypeMetadata metadata) {
            var env = ctx.getEnvironment();
            String secret = clientSecret(env);
            return validId(clientId(env)) && !secret.isEmpty() && !"not-set".equals(secret);
        }
    }

    @Bean
    org.springframework.security.oauth2.jwt.JwtDecoder googleIdTokenDecoder() {
        return org.springframework.security.oauth2.jwt.NimbusJwtDecoder
                .withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
    }

    @Bean
    @Conditional(Configured.class)
    ClientRegistrationRepository googleRegistration(Environment env) {
        var google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId(env)).clientSecret(clientSecret(env))
                .scope("openid", "email", "profile").issuerUri("https://accounts.google.com").build();
        return new InMemoryClientRegistrationRepository(google);
    }
}
