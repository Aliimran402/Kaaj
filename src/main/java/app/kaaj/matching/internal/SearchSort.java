package app.kaaj.matching.internal;

/** The orders of search results ({@code ?sort=}). Each one ends with the post id, so the order is always complete. */
enum SearchSort {
    /** The most recently published first. The default. */
    NEWEST,
    /** The closest first; remote posts last. Needs a point to measure from (the map, or the job seeker's home). */
    NEAREST,
    /** The highest wage first, compared as a monthly amount (a day's wage × 26). */
    WAGE
}
