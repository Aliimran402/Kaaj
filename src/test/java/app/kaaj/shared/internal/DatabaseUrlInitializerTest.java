package app.kaaj.shared.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class DatabaseUrlInitializerTest {

    @Test
    void convertsRenderInternalPostgresUrlWithSslAndDecodedPassword() {
        Map<String, Object> props = DatabaseUrlInitializer.parse(
                "postgresql://kaaj_user:p%40ss%3Aword@dpg-abc123-a.singapore-postgres.render.com/kaaj");

        assertThat(props).containsEntry("spring.datasource.url",
                "jdbc:postgresql://dpg-abc123-a.singapore-postgres.render.com/kaaj?sslmode=require");
        assertThat(props).containsEntry("spring.datasource.username", "kaaj_user");
        assertThat(props).containsEntry("spring.datasource.password", "p@ss:word");
    }

    @Test
    void preservesExplicitPortAndQueryParameters() {
        Map<String, Object> props = DatabaseUrlInitializer.parse(
                "postgres://kaaj:secret@db.example.com:5432/kaaj_prod?connectTimeout=10");

        assertThat(props).containsEntry("spring.datasource.url",
                "jdbc:postgresql://db.example.com:5432/kaaj_prod?connectTimeout=10&sslmode=require");
        assertThat(props).containsEntry("spring.datasource.username", "kaaj");
        assertThat(props).containsEntry("spring.datasource.password", "secret");
    }

    @Test
    void respectsExistingSslModeAndDoesNotForceSslOnLocalhost() {
        assertThat(DatabaseUrlInitializer.parse("postgresql://kaaj:pw@db.example.com/kaaj?sslmode=prefer"))
                .containsEntry("spring.datasource.url", "jdbc:postgresql://db.example.com/kaaj?sslmode=prefer");
        assertThat(DatabaseUrlInitializer.parse("postgresql://kaaj:pw@localhost:5433/kaaj"))
                .containsEntry("spring.datasource.url", "jdbc:postgresql://localhost:5433/kaaj");
    }

    @Test
    void skipsWhenExplicitSpringDatasourceUrlIsPresent() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("SPRING_DATASOURCE_URL", "jdbc:postgresql://custom:5432/db")
                .withProperty("DATABASE_URL", "postgresql://kaaj:pw@render-host/kaaj");

        DatabaseUrlInitializer.apply(env);

        assertThat(env.getPropertySources().contains(DatabaseUrlInitializer.SOURCE_NAME)).isFalse();
    }

    @Test
    void injectsPropertySourceWhenOnlyDatabaseUrlIsPresent() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DATABASE_URL", "postgresql://kaaj:secret@dpg-xyz-a/kaaj");

        DatabaseUrlInitializer.apply(env);

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://dpg-xyz-a/kaaj?sslmode=require");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("kaaj");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("secret");
    }
}
