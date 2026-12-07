package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.nimbusds.jose.*;
import com.nimbusds.jose.jwk.RSAKey;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import org.junit.jupiter.api.AfterAll;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.registration.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.*;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;
import app.kaaj.TestDatabase;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = {"GOOGLE_CLIENT_ID=1234-test.apps.googleusercontent.com", "GOOGLE_CLIENT_SECRET=local-test-only",
        "spring.docker.compose.enabled=false", "DB_PASSWORD=unused", "KAAJ_CODE_SECRET=local-test-secret-for-google-signin"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Import({TestDatabase.class, GoogleSignInTests.LocalProvider.class})
class GoogleSignInTests {
    private static final String CLIENT = "1234-test.apps.googleusercontent.com";
    private static final String ISSUER = "https://accounts.google.com";
    private static final KeyPair KEY = key();
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static HttpServer idp;
    private static String browserToken;
    private static String browserSubject;

    // Exercise the real Spring authorization-code callback. Only the provider's back-channel
    // endpoints are replaced, so no test contacts Google or needs actual OAuth credentials.
    @TestConfiguration(proxyBeanMethods = false)
    static class LocalProvider {
        @Bean static BeanPostProcessor localGoogleEndpoints() throws Exception {
            idp = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            idp.createContext("/", exchange -> {
                var key = new RSAKey.Builder((RSAPublicKey) KEY.getPublic()).keyID("local").build();
                Object body = switch (exchange.getRequestURI().getPath()) {
                    case "/token" -> Map.of("access_token","local","token_type","Bearer","expires_in",120,"id_token",browserToken);
                    case "/keys" -> Map.of("keys", List.of(key.toJSONObject()));
                    case "/user" -> Map.of("sub",browserSubject,"email",browserSubject+"@gmail.com","email_verified",true);
                    default -> Map.of();
                };
                byte[] data = JSON.writeValueAsBytes(body);
                exchange.getResponseHeaders().set("Content-Type","application/json");
                exchange.sendResponseHeaders(200, data.length);
                try (var out = exchange.getResponseBody()) { out.write(data); }
            });
            idp.start();
            String base = "http://127.0.0.1:"+idp.getAddress().getPort();
            return new BeanPostProcessor() {
                public Object postProcessAfterInitialization(Object bean, String name) {
                    if (!(bean instanceof ClientRegistrationRepository registrations) || !name.equals("googleRegistration")) return bean;
                    var google = ClientRegistration.withClientRegistration(registrations.findByRegistrationId("google"))
                            .tokenUri(base+"/token").jwkSetUri(base+"/keys").userInfoUri(base+"/user").build();
                    return new InMemoryClientRegistrationRepository(google);
                }
            };
        }
    }
    @AfterAll static void closeProvider() { if (idp != null) idp.stop(0); }
    @Autowired MockMvc mvc;
    @Autowired org.springframework.jdbc.core.simple.JdbcClient jdbc;
    @TestBean(name = "googleIdTokenDecoder", methodName = "testDecoder") JwtDecoder decoder;

    static JwtDecoder testDecoder() { return NimbusJwtDecoder.withPublicKey((RSAPublicKey) KEY.getPublic()).build(); }

    private static KeyPair key() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    @Test
    void browserRequestsGoogleConsentWithStateNonceAndTheFrontendCallback() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(get("/api/v1/auth/google").param("role", "SEEKER").session(session))
                .andExpect(redirectedUrl("/oauth2/authorization/google"));
        var redirect = mvc.perform(get("/oauth2/authorization/google").session(session).header("Host","localhost:5173")
                .with(req -> { req.setServerName("localhost"); req.setServerPort(5173); return req; }))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        var uri = UriComponentsBuilder.fromUriString(redirect).build();
        assertThat(uri.getHost()).isEqualTo("accounts.google.com");
        assertThat(uri.getQueryParams().getFirst("client_id")).isEqualTo(CLIENT);
        assertThat(uri.getQueryParams().getFirst("redirect_uri")).isEqualTo("http://localhost:5173/login/oauth2/code/google");
        assertThat(uri.getQueryParams().getFirst("state")).isNotBlank();
        String nonce = java.net.URLDecoder.decode(uri.getQueryParams().getFirst("nonce"), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(nonce).isNotBlank();
        browserSubject = UUID.randomUUID().toString();
        browserToken = token(browserSubject, nonce, CLIENT, ISSUER, true);
        mvc.perform(get("/login/oauth2/code/google").session(session)
                .param("state", java.net.URLDecoder.decode(uri.getQueryParams().getFirst("state"), java.nio.charset.StandardCharsets.UTF_8))
                .param("code","local-authorization-code"))
                .andExpect(redirectedUrl("/"));
        mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SEEKER")).andExpect(jsonPath("$.email").value(browserSubject+"@gmail.com"));
        var mobile = new MockHttpSession();
        exchange(mobile, token(browserSubject, challenge(mobile), CLIENT, ISSUER, true), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("SEEKER"));
    }

    @Test
    void mobileSignUpAndReturnUseTheSameKaajAccountAndSingleUseNonce() throws Exception {
        String subject = UUID.randomUUID().toString();
        var session = new MockHttpSession();
        String token = token(subject, challenge(session), CLIENT, ISSUER, true);
        exchange(session, token, "SEEKER").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("SEEKER"));
        mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isOk());
        exchange(session, token, null).andExpect(status().isUnauthorized());
        var next = new MockHttpSession();
        exchange(next, token(subject, challenge(next), CLIENT, ISSUER, true), "EMPLOYER")
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("SEEKER"));
    }

    @Test
    void firstSignInNeedsRoleAndVerifiedGoogleIdentityForThisSessionAndClient() throws Exception {
        var session = new MockHttpSession();
        String s = UUID.randomUUID().toString(), nonce = challenge(session);
        exchange(session, token(s, nonce, "another-client", ISSUER, true), "EMPLOYER").andExpect(status().isUnauthorized());
        exchange(session, token(s, nonce, CLIENT, "https://other.example", true), "EMPLOYER").andExpect(status().isUnauthorized());
        exchange(session, token(s, "different", CLIENT, ISSUER, true), "EMPLOYER").andExpect(status().isUnauthorized());
        exchange(session, token(s, nonce, CLIENT, ISSUER, false), "EMPLOYER").andExpect(status().isBadRequest());
        exchange(session, token(s, challenge(session), CLIENT, ISSUER, true), null).andExpect(status().isBadRequest());
        exchange(session, token(s, challenge(session), CLIENT, ISSUER, true), "ADMIN").andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void aVerifiedPasswordAccountKeepsItsRoleAndOnlyLinksOnce() throws Exception {
        var session = new MockHttpSession();
        String email = UUID.randomUUID()+"@gmail.com";
        jdbc.sql("insert into app_user(email,email_verified,role) values (?,true,'EMPLOYER')").param(email).update();
        String sub = UUID.randomUUID().toString();
        exchange(session, tokenFor(sub, email, challenge(session), CLIENT, ISSUER, true), "SEEKER")
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("EMPLOYER"));
        var otherSession = new MockHttpSession();
        exchange(otherSession, tokenFor("another-"+sub, email, challenge(otherSession), CLIENT, ISSUER, true), null)
                .andExpect(status().isForbidden());
        jdbc.sql("update app_user set status='SUSPENDED' where email=?").param(email).update();
        exchange(otherSession, tokenFor(sub, email, challenge(otherSession), CLIENT, ISSUER, true), null)
                .andExpect(status().isForbidden());
        String thirdParty = UUID.randomUUID()+"@example.org";
        exchange(otherSession, tokenFor("third-"+sub, thirdParty, challenge(otherSession), CLIENT, ISSUER, true), "SEEKER")
                .andExpect(status().isForbidden());
        String admin = UUID.randomUUID()+"@gmail.com";
        jdbc.sql("insert into app_user(email,email_verified,role) values (?,true,'ADMIN')").param(admin).update();
        exchange(otherSession, tokenFor("admin-"+sub, admin, challenge(otherSession), CLIENT, ISSUER, true), null)
                .andExpect(status().isForbidden());
    }

    private String challenge(MockHttpSession session) throws Exception {
        var response = mvc.perform(post("/api/v1/auth/google/challenge").session(session).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.clientId").value(CLIENT)).andReturn().getResponse();
        return JsonMapper.builder().build().readTree(response.getContentAsString()).get("nonce").asString();
    }

    private ResultActions exchange(MockHttpSession session, String token, String role) throws Exception {
        var body = new HashMap<String,String>();
        body.put("idToken", token);
        if (role != null) body.put("role", role);
        return mvc.perform(post("/api/v1/auth/google/token").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(JsonMapper.builder().build().writeValueAsString(body)));
    }

    private String token(String sub, String nonce, String audience, String issuer, boolean verified) throws Exception {
        return tokenFor(sub, sub+"@gmail.com", nonce, audience, issuer, verified);
    }

    private String tokenFor(String sub, String email, String nonce, String audience, String issuer, boolean verified) throws Exception {
        var claims = new JWTClaimsSet.Builder().subject(sub).issuer(issuer).audience(audience)
                .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(120)))
                .claim("email", email).claim("email_verified", verified).claim("nonce",nonce).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("local").build(), claims);
        jwt.sign(new RSASSASigner(KEY.getPrivate()));
        return jwt.serialize();
    }
}
