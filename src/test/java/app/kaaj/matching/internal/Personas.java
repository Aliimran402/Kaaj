package app.kaaj.matching.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.kaaj.job.JobContent;
import app.kaaj.job.JobStatus;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.DocumentCode;

/**
 * Made-up people and posts for the matching tests (context file §4): Rahim, a pickup driver in Tongi with a
 * professional light-vehicle licence, and Mr Karim's transport business. No real person's data.
 */
final class Personas {
    private Personas() {}

    static final Instant NOW = Instant.parse("2026-12-10T06:00:00Z");
    // Tongi, Gazipur, and a point about 4 km south of it
    static final double TONGI_LAT = 23.8915, TONGI_LNG = 90.4023;
    static final double UTTARA_LAT = 23.8550, UTTARA_LNG = 90.4000;

    /** Rahim: pickup driver, 5 years, Tongi, expects Tk 18,000 a month, day shift. */
    static SeekerSummary rahim() {
        return seeker("Rahim Uddin", "pickup-driver", List.of("Light vehicle driving", "Route knowledge – Dhaka"), 5,
                18_000, Set.of(WorkShift.DAY), TONGI_LAT, TONGI_LNG);
    }

    static SeekerSummary seeker(String name, String occupation, List<String> skills, Integer years,
                                Integer expectedMonthly, Set<WorkShift> shifts, Double lat, Double lng) {
        return new SeekerSummary(UUID.randomUUID(), UUID.randomUUID(), name, false, occupation, List.of(), skills,
                years, null, Set.of(), "Tongi, Gazipur", lat, lng, null, expectedMonthly, null,
                expectedMonthly == null ? null : WagePeriod.MONTHLY, JobType.FULL_TIME, shifts, true, 80,
                NOW.minusSeconds(86_400L * 60));
    }

    /** Karim Transport's pickup driver post in Uttara: Tk 16,000–20,000 a month, 2 years, a professional licence. */
    static JobSummary pickupJob() {
        return job("pickup-driver", "পিকআপ চালক", "Pickup driver",
                List.of("Light vehicle driving", "Heavy vehicle driving"), 2, List.of("CERT:pickup-driver"), 20_000,
                WorkShift.DAY, UTTARA_LAT, UTTARA_LNG);
    }

    static JobSummary job(String occupation, String titleBn, String titleEn, List<String> skills, Integer years,
                          List<String> documents, Integer monthlyMax, WorkShift shift, Double lat, Double lng) {
        return new JobSummary(UUID.randomUUID(), UUID.randomUUID(), "Karim Transport", true, titleBn, titleEn,
                occupation, JobType.FULL_TIME, shift, "08:00-18:00", 1, monthlyMax == null ? null : monthlyMax - 4_000,
                monthlyMax, monthlyMax == null ? null : WagePeriod.MONTHLY, monthlyMax, "Uttara, Dhaka", false, lat, lng,
                years, skills, documents, JobStatus.PUBLISHED, NOW.minusSeconds(3_600), NOW.plusSeconds(86_400L * 30),
                (LocalDate) null);
    }

    static JobContent content(JobSummary job, String descriptionEn) {
        return new JobContent(job.id(), job.employerId(), job.titleBn(), job.titleEn(), "বিবরণ", descriptionEn,
                job.wageMin(), job.wageMax(), job.wagePeriod(), job.hours(), job.openings(), job.areaName(),
                job.status(), null, job.publishedAt(), job.publishedAt());
    }

    static MatchFacts.Seeker facts(SeekerSummary profile, List<DocumentCode> documents) {
        return MatchFacts.Seeker.of(profile, documents, 10, TestTaxonomy.terms());
    }

    static MatchFacts.Job facts(JobSummary job) {
        return MatchFacts.Job.of(job, 0.8);
    }

    static List<DocumentCode> codes(String... values) {
        return java.util.Arrays.stream(values).map(DocumentCode::new).toList();
    }
}
