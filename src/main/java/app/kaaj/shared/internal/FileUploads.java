package app.kaaj.shared.internal;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import app.kaaj.shared.ApiException;
import app.kaaj.shared.FileKind;
import app.kaaj.shared.UuidV7;

/** Shared validation, magic-byte type detection and EXIF-stripping image re-encoding for all {@code FileStore} backends. */
final class FileUploads {

    /** "document-….pdf", "photo-….jpg": one folder per FileKind, so the pattern lists every kind's folder. */
    static final Pattern KEY = Pattern.compile("^(" + String.join("|", Arrays.stream(FileKind.values())
            .map(FileKind::folder).toList())
            + ")-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|pdf)$");

    static final Map<String, String> TYPE_BY_EXTENSION = Map.of(
            "jpg", "image/jpeg",
            "png", "image/png",
            "pdf", "application/pdf");

    /** Default ceiling on decoded image pixels (protects JVM heap; lowered on small containers via kaaj.files.max-pixels). */
    static final long DEFAULT_MAX_PIXELS = 40_000_000L;

    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-'};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    record Prepared(String key, String folder, String mediaType, byte[] bytes, String originalName) {}

    private FileUploads() {}

    static Prepared prepare(FileKind kind, byte[] content, String originalName, long maxPixels) {
        if (content == null || content.length == 0) throw ApiException.badRequest("file.empty");
        if (content.length > kind.maxBytes()) throw ApiException.tooLarge("file.too-large", kind.maxMegabytes());
        String mediaType = detect(content);   // from the file's first bytes, never from its name
        if (mediaType == null || !kind.allows(mediaType)) throw ApiException.badRequest(kind.message("file.wrong-type"));

        byte[] toSave = mediaType.startsWith("image/") ? reencode(content, mediaType, kind, maxPixels) : content;
        String key = kind.folder() + "-" + UuidV7.next() + "." + kind.extensionFor(mediaType);
        return new Prepared(key, kind.folder(), mediaType, toSave, cleanName(originalName));
    }

    static Optional<String> folderOf(String key) {
        if (key == null) return Optional.empty();
        Matcher matcher = KEY.matcher(key);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    static boolean isValidKey(String key) {
        return key != null && KEY.matcher(key).matches();
    }

    static String mediaTypeForKey(String key) {
        return TYPE_BY_EXTENSION.get(key.substring(key.lastIndexOf('.') + 1));
    }

    /** The file's real type from its "magic bytes", or null when it is none of the types Kaaj stores. */
    static String detect(byte[] content) {
        if (startsWith(content, PDF)) return "application/pdf";
        if (startsWith(content, PNG)) return "image/png";
        if (startsWith(content, JPEG)) return "image/jpeg";
        return null;
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
        return content.length >= prefix.length && Arrays.equals(content, 0, prefix.length, prefix, 0, prefix.length);
    }

    /**
     * Decodes and re-encodes an image. That keeps only the pixels, so hidden data such as the GPS location where a
     * phone photo was taken is not stored, and a file that only pretends to be an image is refused.
     */
    static byte[] reencode(byte[] content, String mediaType, FileKind kind, long maxPixels) {
        long limit = maxPixels > 0 ? maxPixels : DEFAULT_MAX_PIXELS;
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
            if (readers == null || !readers.hasNext()) throw ApiException.badRequest(kind.message("file.unreadable-image"));
            ImageReader reader = readers.next();
            BufferedImage image;
            try {
                reader.setInput(input, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > limit) {
                    throw ApiException.badRequest("file.image-too-large");
                }
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
            String format = "image/png".equals(mediaType) ? "png" : "jpg";
            if ("jpg".equals(format) && image.getColorModel().hasAlpha()) {
                BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = rgb.createGraphics();
                graphics.drawImage(image, 0, 0, Color.WHITE, null);
                graphics.dispose();
                image = rgb;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(content.length);
            if (!ImageIO.write(image, format, out)) throw ApiException.badRequest(kind.message("file.unreadable-image"));
            return out.toByteArray();
        } catch (IOException e) {
            // Broken or unusual images (for example CMYK JPEGs) are refused rather than stored as they are.
            throw ApiException.badRequest(kind.message("file.unreadable-image"));
        }
    }

    /** "C:\\Users\\me\\licence.pdf" → "licence.pdf", without characters that break a download header. */
    static String cleanName(String name) {
        if (name == null || name.isBlank()) return "file";
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>|*?:;]", "_").strip();
        if (base.isEmpty()) return "file";
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }
}
