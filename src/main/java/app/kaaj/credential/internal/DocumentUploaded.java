package app.kaaj.credential.internal;

import java.util.UUID;

/** A photo was uploaded or retaken: {@link DocumentChecker} reads and checks it in the background, after the commit. */
record DocumentUploaded(UUID documentId) {}
