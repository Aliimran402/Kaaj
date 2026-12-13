package app.kaaj.seeker.internal;

import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.UuidV7;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * Model: a job seeker's profile (table {@code seeker_profile}, migration V120). Every change goes through
 * {@link #update}, which cleans the input and enforces the rules the database CHECKs too.
 */
@Entity
@Table(name = "seeker_profile")
class SeekerProfile implements Persistable<UUID> {
    static final int MAX_OTHER_OCCUPATIONS = 4;
    static final int MAX_SKILLS = 15;
    static final int MAX_EXPERIENCES = 10;

    /** 01XXXXXXXXX after cleaning: the form the database CHECK accepts. */
    private static final Pattern LOCAL_MOBILE = Pattern.compile("^01[3-9]\\d{8}$");

    /** The profile as the seeker fills it in. Occupation codes are checked against the Taxonomy by the service. */
    record Details(
            String fullName, String phone, String homeArea, Double homeLatitude, Double homeLongitude,
            Collection<Language> languages, String primaryOccupation, List<String> otherOccupations,
            List<String> skills, Integer experienceYears, EducationLevel educationLevel, String institution,
            String preferredArea, Integer expectedWageMin, Integer expectedWageMax, WagePeriod wagePeriod,
            JobType jobType, Collection<WorkShift> shifts, boolean openToWork, List<Job> experiences) {}

    /** A past or current job as entered; {@code end} null means "I work here now". */
    record Job(String jobTitle, String employerName, String place, YearMonth start, YearMonth end, String description) {}

    @Id private UUID id;
    private UUID ownerId;
    private String fullName;
    private String phone;
    private String photoKey;
    private String homeArea;
    private Double homeLatitude;
    private Double homeLongitude;
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] languages = {};
    private String primaryOccupation;
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] otherOccupations = {};
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] skills = {};
    private Integer experienceYears;
    @Enumerated(EnumType.STRING) private EducationLevel educationLevel;
    private String institution;
    private String preferredArea;
    private Integer expectedWageMin;
    private Integer expectedWageMax;
    @Enumerated(EnumType.STRING) private WagePeriod wagePeriod;
    @Enumerated(EnumType.STRING) private JobType jobType;
    @JdbcTypeCode(SqlTypes.ARRAY) private String[] shifts = {};
    private boolean openToWork = true;
    private Instant createdAt;
    private Instant updatedAt;

    // Loaded with the profile: the page always shows the work history, and views are built after the transaction.
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "seeker_experience", joinColumns = @JoinColumn(name = "profile_id"))
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<Experience> experiences = new ArrayList<>();

    // The id is set here, not by the database, so tell Spring Data whether the row exists yet (insert vs update).
    @Transient private boolean isNew = true;

    protected SeekerProfile() {}

    static SeekerProfile create(UUID ownerId, Details details, YearMonth thisMonth, Instant now) {
        SeekerProfile p = new SeekerProfile();
        p.id = UuidV7.next();
        p.ownerId = ownerId;
        p.createdAt = now;
        p.update(details, thisMonth, now);
        return p;
    }

    /**
     * Replaces the whole profile with what the form sent (the form always sends every field, so an emptied field is
     * cleared). {@code thisMonth} is today's month in Bangladesh: a job can't start in the future.
     */
    void update(Details d, YearMonth thisMonth, Instant now) {
        if (clean(d.fullName()) == null || clean(d.phone()) == null || clean(d.homeArea()) == null
                || clean(d.primaryOccupation()) == null) {
            throw ApiException.badRequest("seeker.required-missing");   // the controller checks first; just in case
        }
        fullName = clean(d.fullName());
        phone = phone(d.phone());
        homeArea = clean(d.homeArea());
        boolean pinned = d.homeLatitude() != null && d.homeLongitude() != null;
        homeLatitude = pinned ? d.homeLatitude() : null;
        homeLongitude = pinned ? d.homeLongitude() : null;
        languages = names(d.languages(), Language.class);

        primaryOccupation = clean(d.primaryOccupation());
        List<String> others = distinct(d.otherOccupations()).stream()
                .filter(code -> !code.equalsIgnoreCase(primaryOccupation)).toList();
        if (others.size() > MAX_OTHER_OCCUPATIONS) {
            throw ApiException.badRequest("seeker.occupations.too-many", MAX_OTHER_OCCUPATIONS);
        }
        otherOccupations = others.toArray(String[]::new);
        List<String> cleanSkills = distinct(d.skills());
        if (cleanSkills.size() > MAX_SKILLS) throw ApiException.badRequest("seeker.skills.too-many", MAX_SKILLS);
        skills = cleanSkills.toArray(String[]::new);
        experienceYears = d.experienceYears();
        educationLevel = d.educationLevel();
        institution = clean(d.institution());

        preferredArea = clean(d.preferredArea());
        expectedWageMin = d.expectedWageMin();
        expectedWageMax = d.expectedWageMax();
        if (expectedWageMin != null && expectedWageMax != null && expectedWageMin > expectedWageMax) {
            throw ApiException.badRequest("seeker.wage.range");
        }
        boolean hasWage = expectedWageMin != null || expectedWageMax != null;
        wagePeriod = hasWage ? (d.wagePeriod() == null ? WagePeriod.MONTHLY : d.wagePeriod()) : null;
        jobType = d.jobType();
        shifts = names(d.shifts(), WorkShift.class);
        openToWork = d.openToWork();

        replaceExperiences(d.experiences() == null ? List.of() : d.experiences(), thisMonth);
        updatedAt = now;
    }

    private void replaceExperiences(List<Job> jobs, YearMonth thisMonth) {
        if (jobs.size() > MAX_EXPERIENCES) throw ApiException.badRequest("seeker.experience.too-many", MAX_EXPERIENCES);
        List<Experience> replacement = new ArrayList<>();
        for (Job job : jobs) {
            String title = clean(job.jobTitle());
            if (title == null || job.start() == null) throw ApiException.badRequest("seeker.experience.incomplete");
            if (job.start().isAfter(thisMonth) || (job.end() != null && job.end().isAfter(thisMonth))) {
                throw ApiException.badRequest("seeker.experience.future");
            }
            if (job.end() != null && job.end().isBefore(job.start())) {
                throw ApiException.badRequest("seeker.experience.dates");
            }
            replacement.add(new Experience(title, clean(job.employerName()), clean(job.place()), job.start(), job.end(),
                    clean(job.description())));
        }
        experiences.clear();   // the same list object: Hibernate tracks it
        experiences.addAll(replacement);
    }

    /**
     * Sets a new photo.
     *
     * @return the key of the photo it replaces (so the caller can delete that file), or null
     */
    String attachPhoto(String key, Instant now) {
        String previous = photoKey;
        photoKey = key;
        updatedAt = now;
        return previous;
    }

    /** @return the key of the removed photo, or null when there was none */
    String removePhoto(Instant now) {
        return attachPhoto(null, now);
    }

    int completeness() { return Completeness.percent(this); }

    List<Completeness.Missing> missing() { return Completeness.missing(this); }

    SeekerSummary toSummary() {
        return new SeekerSummary(id, ownerId, fullName, photoKey != null, primaryOccupation, getOtherOccupations(),
                getSkills(), experienceYears, educationLevel, getLanguages(), homeArea, homeLatitude, homeLongitude,
                preferredArea, expectedWageMin, expectedWageMax, wagePeriod, jobType, getShifts(), openToWork,
                completeness(), createdAt);
    }

    /** "01712-345 678", "+880 1712 345678" → "01712345678"; null when it isn't a Bangladeshi mobile number. */
    static String phone(String text) {
        String cleaned = clean(text);
        if (cleaned == null) return null;
        String digits = cleaned.replaceAll("[\\s-]", "");
        if (digits.startsWith("+880")) digits = "0" + digits.substring(4);
        else if (digits.startsWith("880")) digits = "0" + digits.substring(3);
        if (!LOCAL_MOBILE.matcher(digits).matches()) throw ApiException.badRequest("seeker.phone.invalid");
        return digits;
    }

    /** Trimmed, without empty entries or repeats (ignoring case), in the order given. */
    private static List<String> distinct(List<String> values) {
        if (values == null) return List.of();
        Map<String, String> byKey = new LinkedHashMap<>();
        for (String value : values) {
            String cleaned = clean(value);
            if (cleaned != null) byKey.putIfAbsent(cleaned.toLowerCase(Locale.ROOT), cleaned);
        }
        return List.copyOf(byKey.values());
    }

    /** Enum values as their names, in the enum's order, each once. */
    private static <E extends Enum<E>> String[] names(Collection<E> values, Class<E> type) {
        EnumSet<E> set = EnumSet.noneOf(type);
        if (values != null) values.stream().filter(Objects::nonNull).forEach(set::add);
        return set.stream().map(Enum::name).toArray(String[]::new);
    }

    private static <E extends Enum<E>> Set<E> parse(String[] names, Class<E> type) {
        EnumSet<E> set = EnumSet.noneOf(type);
        for (String name : names) set.add(Enum.valueOf(type, name));
        return set;
    }

    private static String clean(String text) {
        if (text == null) return null;
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    @Override public UUID getId() { return id; }
    @Override public boolean isNew() { return isNew; }

    @PostLoad
    @PostPersist
    void markNotNew() { isNew = false; }

    UUID getOwnerId() { return ownerId; }
    String getFullName() { return fullName; }
    String getPhone() { return phone; }
    String getPhotoKey() { return photoKey; }
    String getHomeArea() { return homeArea; }
    Double getHomeLatitude() { return homeLatitude; }
    Double getHomeLongitude() { return homeLongitude; }
    Set<Language> getLanguages() { return parse(languages, Language.class); }
    String getPrimaryOccupation() { return primaryOccupation; }
    List<String> getOtherOccupations() { return List.copyOf(Arrays.asList(otherOccupations)); }
    List<String> getSkills() { return List.copyOf(Arrays.asList(skills)); }
    Integer getExperienceYears() { return experienceYears; }
    EducationLevel getEducationLevel() { return educationLevel; }
    String getInstitution() { return institution; }
    String getPreferredArea() { return preferredArea; }
    Integer getExpectedWageMin() { return expectedWageMin; }
    Integer getExpectedWageMax() { return expectedWageMax; }
    WagePeriod getWagePeriod() { return wagePeriod; }
    JobType getJobType() { return jobType; }
    Set<WorkShift> getShifts() { return parse(shifts, WorkShift.class); }
    boolean isOpenToWork() { return openToWork; }
    List<Experience> getExperiences() { return List.copyOf(experiences); }
    Instant getCreatedAt() { return createdAt; }
    Instant getUpdatedAt() { return updatedAt; }
}
