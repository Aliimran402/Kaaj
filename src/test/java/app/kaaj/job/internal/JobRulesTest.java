package app.kaaj.job.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import org.junit.jupiter.api.Test;

/** The posting rules: what a draft needs, what a post that goes live needs, and the closing date. Plain Java. */
class JobRulesTest {

    /** A builder over {@link Job.Details}, starting from a complete post, so each test changes one thing. */
    static final class Post {
        String titleBn = "ড্রাইভার";
        String titleEn = "Driver";
        String descriptionBn = "দিনে ১০ ঘণ্টা গাড়ি চালাতে হবে";
        String descriptionEn = null;
        String occupation = "driver";
        String hours = "08:00-18:00";
        Integer openings = 2;
        Integer wageMin = 15000;
        Integer wageMax = 20000;
        WagePeriod wagePeriod = WagePeriod.MONTHLY;
        Double latitude = 23.89;
        Double longitude = 90.40;
        String areaName = "Tongi, Gazipur";
        boolean remote = false;
        Integer minExperienceYears = 2;
        List<String> skills = List.of("Light vehicle driving");
        List<String> documents = List.of("DRIVING_LIGHT");
        LocalDate deadline = null;

        Job.Details details() {
            return new Job.Details(titleBn, titleEn, descriptionBn, descriptionEn, occupation, JobType.FULL_TIME,
                    WorkShift.DAY, hours, openings, wageMin, wageMax, wagePeriod, latitude, longitude, areaName, remote,
                    minExperienceYears, skills, documents, deadline);
        }

        Optional<String> draft() { return JobRules.checkDraft(details()); }
        Optional<String> submit() { return JobRules.checkSubmit(details()); }
    }

    /** Only a title: the smallest draft. */
    static Post titleOnly() {
        Post post = new Post();
        post.titleEn = null;
        post.descriptionBn = null;
        post.occupation = null;
        post.hours = null;
        post.openings = null;
        post.wageMin = null;
        post.wageMax = null;
        post.wagePeriod = null;
        post.latitude = null;
        post.longitude = null;
        post.areaName = null;
        post.minExperienceYears = null;
        post.skills = null;
        post.documents = null;
        return post;
    }

    @Test
    void aCompletePostCanGoLive() {
        assertThat(new Post().draft()).isEmpty();
        assertThat(new Post().submit()).isEmpty();
    }

    @Test
    void aDraftNeedsOnlyATitleInEitherLanguage() {
        assertThat(titleOnly().draft()).isEmpty();
        Post english = titleOnly();
        english.titleBn = " ";
        english.titleEn = "Driver";
        assertThat(english.draft()).isEmpty();

        Post none = titleOnly();
        none.titleBn = "  ";
        assertThat(none.draft()).contains("job.title.required");
        Post shortTitle = titleOnly();
        shortTitle.titleBn = " A ";
        assertThat(shortTitle.draft()).contains("job.title.length");
        Post badEnglish = new Post();
        badEnglish.titleEn = "D";                             // the Bangla title is fine, the English one isn't
        assertThat(badEnglish.draft()).contains("job.title.length");
        badEnglish.titleEn = "x".repeat(JobRules.MAX_TITLE_LENGTH + 1);
        assertThat(badEnglish.draft()).contains("job.title.length");
    }

    @Test
    void aDraftCanNotGoLiveUntilItIsComplete() {
        assertThat(titleOnly().submit()).contains("job.description.required");

        Post post = new Post();
        post.occupation = " ";
        assertThat(post.submit()).contains("job.category.required");
        post = new Post();
        post.wageMax = null;
        assertThat(post.draft()).isEmpty();
        assertThat(post.submit()).contains("job.wage.required");
        post = new Post();
        post.wagePeriod = null;
        assertThat(post.submit()).contains("job.wage.period-required");
        post = new Post();
        post.hours = "";
        assertThat(post.submit()).contains("job.hours.required");
        post = new Post();
        post.latitude = null;
        post.longitude = null;
        assertThat(post.submit()).contains("job.location.required");
        post = new Post();
        post.areaName = " ";
        assertThat(post.submit()).contains("job.area.required");
    }

    @Test
    void aRemoteJobNeedsNoPlace() {
        Post post = new Post();
        post.remote = true;
        post.latitude = null;
        post.longitude = null;
        post.areaName = null;
        assertThat(post.submit()).isEmpty();
    }

    @Test
    void theWageRangeMustMakeSense() {
        Post post = new Post();
        post.wageMin = 25000;
        assertThat(post.draft()).contains("job.wage.range");
        post.wageMin = 0;
        assertThat(post.draft()).contains("job.wage.invalid");
        post.wageMin = 20000;
        assertThat(post.submit()).isEmpty();                  // a fixed wage: minimum = maximum
        post.wageMax = JobRules.MAX_WAGE + 1;
        assertThat(post.draft()).contains("job.wage.invalid");
    }

    @Test
    void openingsHoursAndExperienceAreChecked() {
        Post post = new Post();
        post.openings = 0;
        assertThat(post.draft()).contains("job.openings.range");
        post.openings = JobRules.MAX_OPENINGS + 1;
        assertThat(post.draft()).contains("job.openings.range");

        post = new Post();
        for (String bad : List.of("8:00-18:00", "08:00", "24:00-06:00", "08:60-18:00", "08:00 - 18:00")) {
            post.hours = bad;
            assertThat(post.draft()).as(bad).contains("job.hours.invalid");
        }
        post.hours = "20:00-06:00";                           // a night shift ends the next morning
        assertThat(post.submit()).isEmpty();

        post.minExperienceYears = -1;
        assertThat(post.draft()).contains("job.experience.range");
        post.minExperienceYears = JobRules.MAX_EXPERIENCE_YEARS + 1;
        assertThat(post.draft()).contains("job.experience.range");
    }

    @Test
    void aMapPinNeedsBothCoordinates() {
        Post post = new Post();
        post.longitude = null;
        assertThat(post.draft()).contains("job.location.incomplete");
    }

    @Test
    void theClosingDateIsTodayOrLaterAndAtMostNinetyDaysAfterThePostWentLive() {
        LocalDate today = LocalDate.of(2026, 12, 5);
        assertThat(JobRules.checkDeadline(null, today, today, 90)).isEmpty();          // no date: 30 days
        assertThat(JobRules.checkDeadline(today, today, today, 90)).isEmpty();         // the last day can be today
        assertThat(JobRules.checkDeadline(today.minusDays(1), today, today, 90)).contains("job.deadline.past");
        assertThat(JobRules.checkDeadline(today.plusDays(90), today, today, 90)).isEmpty();
        assertThat(JobRules.checkDeadline(today.plusDays(91), today, today, 90)).contains("job.deadline.too-late");

        LocalDate wentLive = today.minusDays(60);                                     // live for 60 days already
        assertThat(JobRules.checkDeadline(today.plusDays(30), today, wentLive, 90)).isEmpty();
        assertThat(JobRules.checkDeadline(today.plusDays(31), today, wentLive, 90)).contains("job.deadline.too-late");
    }

    @Test
    void skillsAndDocumentsAreLimited() {
        Post post = new Post();
        post.skills = IntStream.rangeClosed(1, JobRules.MAX_SKILLS + 1).mapToObj(i -> "Skill " + i).toList();
        assertThat(post.draft()).contains("job.skills.too-many");
        post.skills = Collections.nCopies(15, "Driving");     // the same skill many times counts once
        assertThat(post.draft()).isEmpty();
        post.skills = List.of("x".repeat(JobRules.MAX_SKILL_LENGTH + 1));
        assertThat(post.draft()).contains("job.skill.too-long");

        post = new Post();
        post.documents = List.of("DRIVING_LIGHT", "DRIVING_HEAVY", "DRIVING_MEDIUM", "DRIVING_MOTORCYCLE",
                "DRIVING_THREE_WHEELER", "CERT:welder");
        assertThat(post.draft()).contains("job.documents.too-many");
        post.documents = List.of("PASSPORT");
        assertThat(post.draft()).contains("job.document.unknown");
        post.documents = List.of("DRIVING_PRO_HEAVY", "CERT:electrician");
        assertThat(post.submit()).isEmpty();
    }
}
