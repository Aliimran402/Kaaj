package app.kaaj.shared.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.kaaj.TestDatabase;
import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Verifies the prod profile used on Render: PostgreSQL FileStore, /api/v1/health, and disabled OpenAPI docs. */
@SpringBootTest(properties = {
        "KAAJ_CODE_SECRET=test-secret-for-prod-profile-check"
})
@ActiveProfiles("prod")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
class DatabaseFileStoreTests {

    @Autowired FileStore files;
    @Autowired MockMvc mvc;

    @Test
    void prodProfileStoresOpensReencodesAndDeletesFilesInPostgres() throws Exception {
        assertThat(files).isInstanceOf(DatabaseFileStore.class);

        FileStore.StoredFile pdf = files.store(FileKind.DOCUMENT, DiskFileStoreTest.PDF, "cert.pdf");
        assertThat(pdf.key()).matches("document-[0-9a-f-]{36}\\.pdf");
        assertThat(files.open(pdf.key())).get().satisfies(content -> {
            assertThat(content.mediaType()).isEqualTo("application/pdf");
            assertThat(content.bytes()).isEqualTo(DiskFileStoreTest.PDF);
        });
        files.delete(pdf.key());
        assertThat(files.open(pdf.key())).isEmpty();

        FileStore.StoredFile photo = files.store(FileKind.PHOTO, DiskFileStoreTest.png(), "avatar.png");
        assertThat(photo.key()).matches("photo-[0-9a-f-]{36}\\.png");
        assertThat(files.open(photo.key())).get().extracting(FileStore.FileContent::mediaType).isEqualTo("image/png");
        files.delete(photo.key());
        assertThat(files.open(photo.key())).isEmpty();

        assertThat(files.open("../etc/passwd")).isEmpty();
    }

    @Test
    void prodProfileExposesHealthAndDisablesSwaggerApiDocs() throws Exception {
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isNotFound());
    }
}
