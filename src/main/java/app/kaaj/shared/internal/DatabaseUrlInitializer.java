package app.kaaj.shared.internal;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

/**
 * Translates a libpq-style {@code DATABASE_URL} ({@code postgresql://user:pass@host[:port]/db}) — the format Render
 * injects via {@code fromDatabase: connectionString} — into Spring Boot's JDBC datasource properties.
 * Skipped when {@code SPRING_DATASOURCE_URL} is set explicitly or when {@code DATABASE_URL} is absent.
 */
public class DatabaseUrlInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    static final String SOURCE_NAME = "renderDatabaseUrl";

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        apply(context.getEnvironment());
    }

    static void apply(ConfigurableEnvironment env) {
        if (StringUtils.hasText(env.getProperty("SPRING_DATASOURCE_URL"))) return;
        String raw = env.getProperty("DATABASE_URL");
        if (!StringUtils.hasText(raw)) return;
        String trimmed = raw.strip();
        if (!trimmed.startsWith("postgres://") && !trimmed.startsWith("postgresql://")) return;

        Map<String, Object> props = parse(trimmed);
        if (!props.isEmpty()) {
            env.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, props));
        }
    }

    static Map<String, Object> parse(String raw) {
        URI uri = URI.create(raw);
        String host = uri.getHost();
        if (!StringUtils.hasText(host)) {
            throw new IllegalArgumentException("DATABASE_URL is missing a host");
        }
        int port = uri.getPort();
        String path = uri.getRawPath();
        String database = path == null ? "" : (path.startsWith("/") ? path.substring(1) : path);
        if (!StringUtils.hasText(database)) {
            throw new IllegalArgumentException("DATABASE_URL is missing a database name");
        }

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(host);
        if (port > 0) jdbc.append(':').append(port);
        jdbc.append('/').append(database);

        String query = uri.getRawQuery();
        boolean hasSslMode = StringUtils.hasText(query) && query.toLowerCase(java.util.Locale.ROOT).contains("sslmode=");
        boolean localHost = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "::1".equals(host);
        if (StringUtils.hasText(query)) {
            jdbc.append('?').append(query);
            if (!hasSslMode && !localHost) jdbc.append("&sslmode=require");
        } else if (!localHost) {
            jdbc.append("?sslmode=require");
        }

        Map<String, Object> props = new LinkedHashMap<>();
        props.put("spring.datasource.url", jdbc.toString());
        String userInfo = uri.getRawUserInfo();
        if (StringUtils.hasText(userInfo)) {
            int colon = userInfo.indexOf(':');
            if (colon >= 0) {
                props.put("spring.datasource.username", decode(userInfo.substring(0, colon)));
                props.put("spring.datasource.password", decode(userInfo.substring(colon + 1)));
            } else {
                props.put("spring.datasource.username", decode(userInfo));
            }
        }
        return props;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
