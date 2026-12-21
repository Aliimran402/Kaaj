package app.kaaj.shared.internal;

import java.util.Optional;

import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Stores uploaded files in PostgreSQL ({@code stored_file}, migration V390) when {@code kaaj.files.store=database}.
 * Keeps profile photos and pending certificates across restarts on hosts without a persistent disk (e.g. Render Free).
 */
@Component
@ConditionalOnProperty(name = "kaaj.files.store", havingValue = "database")
class DatabaseFileStore implements FileStore {

    private final JdbcClient jdbc;
    private final long maxPixels;

    @Autowired
    DatabaseFileStore(JdbcClient jdbc,
                      @Value("${kaaj.files.max-pixels:40000000}") long maxPixels) {
        this.jdbc = jdbc;
        this.maxPixels = maxPixels;
    }

    DatabaseFileStore(JdbcClient jdbc) {
        this(jdbc, FileUploads.DEFAULT_MAX_PIXELS);
    }

    @Override
    public StoredFile store(FileKind kind, byte[] content, String originalName) {
        FileUploads.Prepared prepared = FileUploads.prepare(kind, content, originalName, maxPixels);
        jdbc.sql("INSERT INTO stored_file (key, media_type, bytes) VALUES (:key, :mediaType, :bytes)")
                .param("key", prepared.key())
                .param("mediaType", prepared.mediaType())
                .param("bytes", prepared.bytes())
                .update();
        return new StoredFile(prepared.key(), prepared.mediaType(), prepared.bytes().length, prepared.originalName());
    }

    @Override
    public Optional<FileContent> open(String key) {
        if (!FileUploads.isValidKey(key)) return Optional.empty();
        return jdbc.sql("SELECT media_type, bytes FROM stored_file WHERE key = :key")
                .param("key", key)
                .query((rs, row) -> new FileContent(key, rs.getString("media_type"), rs.getBytes("bytes")))
                .optional();
    }

    @Override
    public void delete(String key) {
        if (!FileUploads.isValidKey(key)) return;
        jdbc.sql("DELETE FROM stored_file WHERE key = :key")
                .param("key", key)
                .update();
    }
}
