package app.kaaj.shared;

import java.util.Map;

/**
 * The kinds of file Kaaj stores, with the types they allow (checked by content, not by name) and their size limit.
 * The map value is the file extension used in the key. Add a kind here when a feature needs a new one.
 */
public enum FileKind {

    /** Verification documents: trade licences, national IDs, certificates. */
    DOCUMENT("document", "", 3 * 1024 * 1024, Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "application/pdf", "pdf")),

    /** Profile photos (M1-2): images only. The web app shrinks a phone photo before uploading it. */
    PHOTO("photo", ".photo", 3 * 1024 * 1024, Map.of(
            "image/jpeg", "jpg",
            "image/png", "png"));

    private final String folder;
    private final String messageSuffix;
    private final long maxBytes;
    private final Map<String, String> extensionByType;

    FileKind(String folder, String messageSuffix, long maxBytes, Map<String, String> extensionByType) {
        this.folder = folder;
        this.messageSuffix = messageSuffix;
        this.maxBytes = maxBytes;
        this.extensionByType = extensionByType;
    }

    /**
     * The message key for a problem with this kind of file: "file.wrong-type" for documents, "file.wrong-type.photo"
     * for photos (a photo's message must not suggest uploading a PDF). Both keys are in messages*.properties.
     */
    public String message(String key) { return key + messageSuffix; }

    public String folder() { return folder; }
    public long maxBytes() { return maxBytes; }
    public long maxMegabytes() { return maxBytes / (1024 * 1024); }
    public boolean allows(String mediaType) { return extensionByType.containsKey(mediaType); }
    public String extensionFor(String mediaType) { return extensionByType.get(mediaType); }
}
