package app.kaaj.credential.internal;

/**
 * Where a document is in its check:
 * <pre>
 *   upload ──▶ PENDING ──rules pass──▶ VERIFIED ──expiry date passed (daily job)──▶ EXPIRED
 *                 │  ▲                    ▲
 *   rules unsure  ▼  │ retake             │ admin approves
 *            NEEDS_REVIEW ────────────────┘
 *                 │ admin rejects            (already expired when read: EXPIRED at once)
 *                 ▼
 *              REJECTED
 * </pre>
 */
enum DocumentStatus {
    PENDING, VERIFIED, NEEDS_REVIEW, REJECTED, EXPIRED;

    /** Only these still need the photo: the background check reads it, an admin looks at it. */
    boolean keepsFile() { return this == PENDING || this == NEEDS_REVIEW; }
}
