package app.kaaj.application.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import app.kaaj.shared.ApiException;

/**
 * Model: when and where an interview takes place (M3-2). The employer gives all three when they move an application to
 * INTERVIEWED, and the job seeker sees them on their timeline. Date and time are Bangladesh time, as typed.
 */
record Interview(LocalDate date, LocalTime time, String place) {
    static final ZoneId BANGLADESH = ZoneId.of("Asia/Dhaka");
    static final int MIN_PLACE = 2;
    static final int MAX_PLACE = 200;
    /** How far ahead an interview can be set. */
    static final int MAX_DAYS_AHEAD = 60;

    /**
     * The employer's interview details, checked: all three are needed, the moment can't have passed and must be within
     * {@link #MAX_DAYS_AHEAD} days. Spaces around the place are trimmed. Answers 400 with a message code otherwise.
     */
    static Interview checked(LocalDate date, LocalTime time, String place, Instant now) {
        String cleaned = place == null ? "" : place.strip();
        if (date == null || time == null || cleaned.length() < MIN_PLACE) {
            throw ApiException.badRequest("application.interview.required");
        }
        if (cleaned.length() > MAX_PLACE) throw ApiException.badRequest("application.interview.place-too-long", MAX_PLACE);
        LocalDateTime here = LocalDateTime.ofInstant(now, BANGLADESH);
        if (LocalDateTime.of(date, time.withSecond(0).withNano(0)).isBefore(here.withSecond(0).withNano(0))) {
            throw ApiException.badRequest("application.interview.past");
        }
        if (date.isAfter(here.toLocalDate().plusDays(MAX_DAYS_AHEAD))) {
            throw ApiException.badRequest("application.interview.too-far", MAX_DAYS_AHEAD);
        }
        return new Interview(date, time.withSecond(0).withNano(0), cleaned);
    }
}
