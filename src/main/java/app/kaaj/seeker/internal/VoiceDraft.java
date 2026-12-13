package app.kaaj.seeker.internal;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Taxonomy;

/**
 * Model: profile values suggested by a voice note, checked against the same rules as the profile form: occupations are
 * Taxonomy codes, numbers are in range, texts fit, the phone number is a Bangladeshi mobile. Anything that doesn't fit
 * is left out rather than corrected. Nothing here is saved: the job seeker reviews it and saves the form.
 */
record VoiceDraft(
        String fullName,
        String phone,
        String homeArea,
        String preferredArea,
        String primaryOccupation,
        List<String> otherOccupations,
        List<String> skills,
        Integer experienceYears,
        EducationLevel educationLevel,
        Set<Language> languages,
        Integer expectedWageMin,
        Integer expectedWageMax,
        WagePeriod wagePeriod,
        JobType jobType,
        Set<WorkShift> shifts) {

    private static final int MAX_WAGE = 10_000_000;

    /** The parts of the profile a voice note can fill, in the order the review screen shows them. */
    static final List<String> FIELDS = List.of("fullName", "primaryOccupation", "otherOccupations", "skills",
            "experienceYears", "homeArea", "preferredArea", "expectedWage", "jobType", "shifts", "educationLevel",
            "languages", "phone");

    /** Worth saying, and missed: the review screen suggests saying them next time. */
    private static final List<String> WORTH_SAYING = List.of("fullName", "primaryOccupation", "skills",
            "experienceYears", "homeArea", "preferredArea", "expectedWage", "shifts", "educationLevel");

    static VoiceDraft from(VoiceReading reading, Taxonomy taxonomy) {
        List<String> occupations = occupations(reading.occupations(), taxonomy);
        Integer min = wage(reading.expectedWageMin());
        Integer max = wage(reading.expectedWageMax());
        if (min != null && max != null && min > max) {
            Integer swap = min;
            min = max;
            max = swap;
        }
        boolean hasWage = min != null || max != null;
        WagePeriod period = hasWage ? enumOf(WagePeriod.class, reading.wagePeriod()).orElse(WagePeriod.MONTHLY) : null;
        Integer years = reading.experienceYears();
        return new VoiceDraft(
                text(reading.fullName(), 2, 120),
                phone(reading.phone()),
                text(reading.homeArea(), 1, 120),
                text(reading.preferredArea(), 1, 120),
                occupations.isEmpty() ? null : occupations.getFirst(),
                occupations.size() > 1 ? List.copyOf(occupations.subList(1, occupations.size())) : List.of(),
                skills(reading.skills()),
                years != null && years >= 0 && years <= 60 ? years : null,
                enumOf(EducationLevel.class, reading.educationLevel()).orElse(null),
                enums(Language.class, reading.languages()),
                min,
                max,
                period,
                enumOf(JobType.class, reading.jobType()).orElse(null),
                enums(WorkShift.class, reading.shifts()));
    }

    /** What the voice note filled, in {@link #FIELDS} order. */
    List<String> heard() {
        Map<String, Boolean> filled = new LinkedHashMap<>();
        filled.put("fullName", fullName != null);
        filled.put("primaryOccupation", primaryOccupation != null);
        filled.put("otherOccupations", !otherOccupations.isEmpty());
        filled.put("skills", !skills.isEmpty());
        filled.put("experienceYears", experienceYears != null);
        filled.put("homeArea", homeArea != null);
        filled.put("preferredArea", preferredArea != null);
        filled.put("expectedWage", expectedWageMin != null || expectedWageMax != null);
        filled.put("jobType", jobType != null);
        filled.put("shifts", !shifts.isEmpty());
        filled.put("educationLevel", educationLevel != null);
        filled.put("languages", !languages.isEmpty());
        filled.put("phone", phone != null);
        return filled.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).toList();
    }

    /** Parts worth saying that the voice note didn't fill. */
    List<String> notHeard() {
        List<String> heard = heard();
        return WORTH_SAYING.stream().filter(field -> !heard.contains(field)).toList();
    }

    /** A combination: the AI's values first, the rules' for anything the AI left out. */
    static VoiceReading fillGaps(VoiceReading first, VoiceReading second) {
        return new VoiceReading(
                blank(first.transcript()) ? second.transcript() : first.transcript(),
                blank(first.fullName()) ? second.fullName() : first.fullName(),
                blank(first.phone()) ? second.phone() : first.phone(),
                blank(first.homeArea()) ? second.homeArea() : first.homeArea(),
                blank(first.preferredArea()) ? second.preferredArea() : first.preferredArea(),
                empty(first.occupations()) ? second.occupations() : first.occupations(),
                empty(first.skills()) ? second.skills() : first.skills(),
                first.experienceYears() == null ? second.experienceYears() : first.experienceYears(),
                blank(first.educationLevel()) ? second.educationLevel() : first.educationLevel(),
                empty(first.languages()) ? second.languages() : first.languages(),
                first.expectedWageMin() == null && first.expectedWageMax() == null
                        ? second.expectedWageMin() : first.expectedWageMin(),
                first.expectedWageMin() == null && first.expectedWageMax() == null
                        ? second.expectedWageMax() : first.expectedWageMax(),
                blank(first.wagePeriod()) ? second.wagePeriod() : first.wagePeriod(),
                blank(first.jobType()) ? second.jobType() : first.jobType(),
                empty(first.shifts()) ? second.shifts() : first.shifts());
    }

    // ---- checks

    /** Codes as they are, or names looked up spelling-tolerantly ("ড্রাইভার" → driver); five at most, no repeats. */
    private static List<String> occupations(List<String> said, Taxonomy taxonomy) {
        Set<String> codes = new LinkedHashSet<>();
        for (String value : said == null ? List.<String>of() : said) {
            if (blank(value)) continue;
            String wanted = value.strip();
            Optional<Taxonomy.Occupation> exact = taxonomy.occupation(wanted.toLowerCase(Locale.ROOT));
            Optional<Taxonomy.Occupation> found = exact.isPresent() ? exact
                    : taxonomy.matchOccupations(wanted).stream().findFirst();
            found.ifPresent(occupation -> codes.add(occupation.code()));
            if (codes.size() == 1 + SeekerProfile.MAX_OTHER_OCCUPATIONS) break;
        }
        return new ArrayList<>(codes);
    }

    private static List<String> skills(List<String> said) {
        Map<String, String> byKey = new LinkedHashMap<>();
        for (String value : said == null ? List.<String>of() : said) {
            String skill = text(value, 1, 60);
            if (skill != null) byKey.putIfAbsent(skill.toLowerCase(Locale.ROOT), skill);
            if (byKey.size() == SeekerProfile.MAX_SKILLS) break;
        }
        return List.copyOf(byKey.values());
    }

    private static String phone(String said) {
        if (blank(said)) return null;
        try {
            return SeekerProfile.phone(said);
        } catch (ApiException notAMobile) {
            return null;
        }
    }

    private static Integer wage(Integer value) {
        return value != null && value > 0 && value <= MAX_WAGE ? value : null;
    }

    private static String text(String value, int min, int max) {
        if (blank(value)) return null;
        String cleaned = value.strip().replaceAll("\\s+", " ");
        int length = cleaned.codePointCount(0, cleaned.length());
        return length >= min && length <= max ? cleaned : null;
    }

    private static <E extends Enum<E>> Optional<E> enumOf(Class<E> type, String name) {
        if (blank(name)) return Optional.empty();
        try {
            return Optional.of(Enum.valueOf(type, name.strip().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException notOne) {
            return Optional.empty();
        }
    }

    private static <E extends Enum<E>> Set<E> enums(Class<E> type, List<String> names) {
        EnumSet<E> set = EnumSet.noneOf(type);
        for (String name : names == null ? List.<String>of() : names) enumOf(type, name).ifPresent(set::add);
        return set;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean empty(List<String> values) {
        return values == null || values.isEmpty();
    }
}
