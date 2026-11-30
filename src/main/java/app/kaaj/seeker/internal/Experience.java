package app.kaaj.seeker.internal;

import java.time.LocalDate;
import java.time.YearMonth;

import jakarta.persistence.Embeddable;

/**
 * Model: one past or current job in the seeker's work history (a row in {@code seeker_experience}).
 * Months are kept as the 1st day of the month; {@code endMonth} null means they still work there.
 */
@Embeddable
class Experience {
    private String jobTitle;
    private String employerName;
    private String place;
    private LocalDate startMonth;
    private LocalDate endMonth;
    private String description;

    protected Experience() {}

    Experience(String jobTitle, String employerName, String place, YearMonth start, YearMonth end, String description) {
        this.jobTitle = jobTitle;
        this.employerName = employerName;
        this.place = place;
        this.startMonth = start.atDay(1);
        this.endMonth = end == null ? null : end.atDay(1);
        this.description = description;
    }

    String getJobTitle() { return jobTitle; }
    String getEmployerName() { return employerName; }
    String getPlace() { return place; }
    YearMonth getStart() { return YearMonth.from(startMonth); }
    YearMonth getEnd() { return endMonth == null ? null : YearMonth.from(endMonth); }
    String getDescription() { return description; }
    boolean isCurrent() { return endMonth == null; }
}
