package app.kaaj.shared.internal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

import app.kaaj.shared.FileKind;
import app.kaaj.shared.FileStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Saves files on the server's disk under {@code kaaj.files.dir} (default {@code data/uploads}, git-ignored),
 * one folder per {@link FileKind}. A key looks like {@code document-0193c8b0-....pdf}.
 */
@Component
@ConditionalOnProperty(name = "kaaj.files.store", havingValue = "disk", matchIfMissing = true)
class DiskFileStore implements FileStore {

    private final Path root;
    private final long maxPixels;

    @Autowired
    DiskFileStore(@Value("${kaaj.files.dir:data/uploads}") String dir,
                  @Value("${kaaj.files.max-pixels:40000000}") long maxPixels) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        this.maxPixels = maxPixels;
    }

    DiskFileStore(String dir) {
        this(dir, FileUploads.DEFAULT_MAX_PIXELS);
    }

    @Override
    public StoredFile store(FileKind kind, byte[] content, String originalName) {
        FileUploads.Prepared prepared = FileUploads.prepare(kind, content, originalName, maxPixels);
        try {
            Path folder = Files.createDirectories(root.resolve(prepared.folder()));
            Files.write(folder.resolve(prepared.key()), prepared.bytes(),
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save the file", e);
        }
        return new StoredFile(prepared.key(), prepared.mediaType(), prepared.bytes().length, prepared.originalName());
    }

    @Override
    public Optional<FileContent> open(String key) {
        return pathOf(key).filter(Files::isRegularFile).map(path -> {
            try {
                return new FileContent(key, FileUploads.mediaTypeForKey(key), Files.readAllBytes(path));
            } catch (IOException e) {
                throw new UncheckedIOException("Could not read the file", e);
            }
        });
    }

    @Override
    public void delete(String key) {
        pathOf(key).ifPresent(path -> {
            try {
                Files.deleteIfExists(path);
            } catch (IOException e) {
                throw new UncheckedIOException("Could not delete the file", e);
            }
        });
    }

    /** Only well-formed keys map to a path, so a key can never point outside the store (no "../"). */
    private Optional<Path> pathOf(String key) {
        return FileUploads.folderOf(key).map(folder -> root.resolve(folder).resolve(key));
    }

    static String detect(byte[] content) {
        return FileUploads.detect(content);
    }

    static byte[] reencode(byte[] content, String mediaType, FileKind kind) {
        return FileUploads.reencode(content, mediaType, kind, FileUploads.DEFAULT_MAX_PIXELS);
    }

    static String cleanName(String name) {
        return FileUploads.cleanName(name);
    }
}
