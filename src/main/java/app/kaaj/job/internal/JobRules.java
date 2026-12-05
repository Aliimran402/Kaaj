package app.kaaj.job.internal;

import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Pattern;

import app.kaaj.shared.DocumentCode;

/**
 * Model: the posting rules, in plain Java so they are easy to test. Each check answers with the first problem as a
 * message code (messages.properties), or nothing when the post is fine. The web app's form has the same rules.
 * <ul>
 *   <li>A draft needs only a title (in Bangla or English), but whatever is filled in must be valid.</li>
 *   <li>A post that goes live also needs a description, a category, the wage range and what it is paid per (wages are
 *       always shown up front), the working hours, and a place (a map pin and the area) unless it is remote.</li>
 *   <li>A closing date (optional) is today or later, and at most 90 days after the post first went live.</li>
 * </ul>
 * The service also checks the category and the certificates' trades against the Taxonomy.
 */
final class JobRules {

    /** "08:00-18:00". A night shift may end the next morning ("20:00-06:00"). */
    static final Pattern HOURS = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d-([01]\\d|2[0-3]):[0-5]\\d$");
    static final int MAX_TITLE_LENGTH = 120;
    static final int MAX_WAGE = 10_000_000;
    static final int MAX_OPENINGS = 1000;
    static final int MAX_EXPERIENCE_YEARS = 50;
    static final int MAX_SKILLS = 10;
    static final int MAX_SKILL_LENGTH = 60;
    static final int MAX_DOCUMENTS = 5;

    private JobRules() {}

    /** The first problem with a draft (saved, not published), if any. */
    static Optional<String> checkDraft(Job.Details d) {
        if (firstNonBlank(d.titleBn(), d.titleEn()) == null) return Optional.of("job.title.required");
        if (badTitle(d.titleBn()) || badTitle(d.titleEn())) return Optional.of("job.title.length");
        if (d.openings() != null && (d.openings() < 1 || d.openings() > MAX_OPENINGS)) return Optional.of("job.openings.range");
        if (outOfRange(d.wageMin()) || outOfRange(d.wageMax())) return Optional.of("job.wage.invalid");
        if (d.wageMin() != null && d.wageMax() != null && d.wageMin() > d.wageMax()) return Optional.of("job.wage.range");
        if (d.hours() != null && !d.hours().isBlank() && !HOURS.matcher(d.hours().strip()).matches()) {
            return Optional.of("job.hours.invalid");
        }
        Integer years = d.minExperienceYears();
        if (years != null && (years < 0 || years > MAX_EXPERIENCE_YEARS)) return Optional.of("job.experience.range");
        if ((d.latitude() == null) != (d.longitude() == null)) return Optional.of("job.location.incomplete");
        if (Job.distinctIgnoringCase(d.skills()).size() > MAX_SKILLS) return Optional.of("job.skills.too-many");
        if (d.skills().stream().anyMatch(skill -> skill != null && skill.strip().length() > MAX_SKILL_LENGTH)) {
            return Optional.of("job.skill.too-long");
        }
        if (d.requiredDocuments().size() > MAX_DOCUMENTS) return Optional.of("job.documents.too-many");
        if (d.requiredDocuments().stream().anyMatch(code -> DocumentCode.parse(code).isEmpty())) {
            return Optional.of("job.document.unknown");
        }
        return Optional.empty();
    }

    /** The first problem with a post that is about to go live, if any. */
    static Optional<String> checkSubmit(Job.Details d) {
        Optional<String> draftProblem = checkDraft(d);
        if (draftProblem.isPresent()) return draftProblem;
        if (firstNonBlank(d.descriptionBn(), d.descriptionEn()) == null) return Optional.of("job.description.required");
        if (d.occupationCode() == null || d.occupationCode().isBlank()) return Optional.of("job.category.required");
        if (d.wageMin() == null || d.wageMax() == null) return Optional.of("job.wage.required");
        if (d.wagePeriod() == null) return Optional.of("job.wage.period-required");
        if (d.hours() == null || d.hours().isBlank()) return Optional.of("job.hours.required");
        if (!d.remote()) {
            if (d.latitude() == null) return Optional.of("job.location.required");
            if (d.areaName() == null || d.areaName().isBlank()) return Optional.of("job.area.required");
        }
        return Optional.empty();
    }

    /** A title that is filled in must have 2 to 120 characters (a blank one is copied from the other language). */
    private static boolean badTitle(String title) {
        if (title == null || title.isBlank()) return false;
        int length = title.strip().length();
        return length < 2 || length > MAX_TITLE_LENGTH;
    }

    /**
     * The first problem with a closing date, if any: it can't have passed, and a post stays open at most
     * {@code maxOpenDays} after the day it first went live ({@code firstDay}: today for a post that hasn't yet). All days
     * are in Bangladesh time. No date is fine: the post then closes 30 days after it first went live.
     */
    static Optional<String> checkDeadline(LocalDate deadline, LocalDate today, LocalDate firstDay, int maxOpenDays) {
        if (deadline == null) return Optional.empty();
        if (deadline.isBefore(today)) return Optional.of("job.deadline.past");
        if (deadline.isAfter(firstDay.plusDays(maxOpenDays))) return Optional.of("job.deadline.too-late");
        return Optional.empty();
    }

    private static boolean outOfRange(Integer wage) {
        return wage != null && (wage <= 0 || wage > MAX_WAGE);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b != null && !b.isBlank() ? b : null;
    }
}
