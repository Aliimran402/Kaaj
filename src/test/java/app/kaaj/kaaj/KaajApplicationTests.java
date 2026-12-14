package app.kaaj.kaaj;

import app.kaaj.TestDatabase;
import org.springframework.context.annotation.Import;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "kaaj.codes.secret=test-only-code-secret-for-isolated-db",
        "kaaj.admin.email=admin@test.kaaj", "kaaj.admin.password=TestAdmin123!"})
@Import(TestDatabase.class)
class KaajApplicationTests {

	@Test
	void contextLoads() {
	}

}
