package app.kaaj.credential.internal;

import app.kaaj.shared.FileStore;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Deletes photos only once the database agrees, so a file and its row never get out of step. */
final class FileCleanup {
    private FileCleanup() {}

    /**
     * After the current transaction: committed, delete {@code unusedKey} (a photo the document no longer needs); rolled
     * back, delete {@code newKey} (a photo stored for a change that didn't happen). Either key may be null.
     */
    static void afterTransaction(FileStore files, String newKey, String unusedKey) {
        if (newKey == null && unusedKey == null) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Files are deleted after a transaction; call this inside one");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                String key = status == STATUS_COMMITTED ? unusedKey : newKey;
                if (key != null) files.delete(key);
            }
        });
    }
}
