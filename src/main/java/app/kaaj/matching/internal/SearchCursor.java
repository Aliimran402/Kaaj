package app.kaaj.matching.internal;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import app.kaaj.shared.ApiException;

/**
 * Model: where the next page of results starts, as a keyset: the sort value of the last result shown and its id. The
 * next page holds the posts after that pair in the sort order, so pages never repeat or skip a post, even when posts
 * are published in between. The value per sort: NEWEST the publication time, NEAREST the distance in metres
 * ("Infinity" for remote posts, which come last), WAGE the monthly wage. The client gets an opaque string
 * ({@code nextCursor}) and sends it back as {@code ?cursor=}; it only works with the sort it was made for.
 */
record SearchCursor(SearchSort sort, String value, UUID id) {

    static SearchCursor newest(Instant publishedAt, UUID id) {
        return new SearchCursor(SearchSort.NEWEST, publishedAt.toString(), id);
    }

    static SearchCursor nearest(double metres, UUID id) {
        return new SearchCursor(SearchSort.NEAREST, Double.toString(metres), id);
    }

    static SearchCursor wage(int monthly, UUID id) {
        return new SearchCursor(SearchSort.WAGE, Integer.toString(monthly), id);
    }

    Instant publishedAt() {
        return Instant.parse(value);
    }

    /** The exact distance of the last result: {@link Double#toString} writes it so that it reads back the same. */
    double metres() {
        return Double.parseDouble(value);
    }

    int wage() {
        return Integer.parseInt(value);
    }

    String encode() {
        String raw = sort.name() + "|" + value + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Reads a cursor for this sort; 400 {@code error.bad-cursor} for anything else. */
    static SearchCursor decode(String encoded, SearchSort sort) {
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8).split("\\|", -1);
            if (parts.length != 3 || !parts[0].equals(sort.name())) throw new IllegalArgumentException(encoded);
            SearchCursor cursor = new SearchCursor(sort, parts[1], UUID.fromString(parts[2]));
            switch (sort) {   // the value must read as what this sort compares
                case NEWEST -> cursor.publishedAt();
                case NEAREST -> {
                    if (Double.isNaN(cursor.metres())) throw new IllegalArgumentException(encoded);
                }
                case WAGE -> cursor.wage();
            }
            return cursor;
        } catch (RuntimeException e) {
            throw ApiException.badRequest("error.bad-cursor");
        }
    }
}
