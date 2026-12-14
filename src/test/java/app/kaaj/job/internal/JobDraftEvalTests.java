package app.kaaj.job.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import app.kaaj.AiEvalSupport;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * M3-5's evaluation set: 15 made-up employer sentences (Bangla, English, Banglish) go through the assistant as the
 * employer would use it ({@link JobDrafts}: the AI with the Java checks), and each draft must have what the sentence
 * says: the category, the number of people, the wage and its period, the place and (when said) the shift, and titles in
 * both languages. The AI must answer for at least 13 sentences, 90 % of the checked facts must be right, and a draft
 * must never invent a wage. Off by default (see {@link AiEvalSupport}):
 * <pre>
 *   .\mvnw.cmd test "-Dtest=JobDraftEvalTests" "-Dai-eval=true"
 * </pre>
 */
@Tag("ai-eval")
@EnabledIfSystemProperty(named = "ai-eval", matches = "true")
class JobDraftEvalTests extends AiEvalSupport {

    /**
     * What a sentence says. A place is Kaaj's English name for it (the Java checks turn টঙ্গী into Tongi). Null: not
     * said (the draft must then have no wage; other facts are not checked).
     */
    record Case(String sentence, String occupation, Integer openings, Integer wageMin, Integer wageMax,
                WagePeriod period, String place, WorkShift shift) {}

    static final List<Case> CASES = List.of(
            new Case("Need 2 pickup drivers in Tongi, Tk 16,000-20,000 a month, 8am to 6pm",
                    "pickup-driver", 2, 16000, 20000, WagePeriod.MONTHLY, "Tongi", null),
            new Case("টঙ্গীতে ৩ জন সেলাই অপারেটর লাগবে, মাসে ১২০০০ টাকা",
                    "sewing-operator", 3, 12000, 12000, WagePeriod.MONTHLY, "Tongi", null),
            new Case("Mirpur e ekjon cook lagbe, dine 800 taka",
                    "cook", 1, 800, 800, WagePeriod.DAILY, "Mirpur", null),
            new Case("Security guard for night shift in Gulshan, 14000 taka per month",
                    "security-guard", null, 14000, 14000, WagePeriod.MONTHLY, "Gulshan", WorkShift.NIGHT),
            new Case("Electrician needed in Uttara, daily 1000 taka",
                    "electrician", null, 1000, 1000, WagePeriod.DAILY, "Uttara", null),
            new Case("Delivery rider with own motorcycle, Dhanmondi, 18000-22000 monthly",
                    "delivery-rider", null, 18000, 22000, WagePeriod.MONTHLY, "Dhanmondi", null),
            new Case("২ জন রাজমিস্ত্রি দরকার, সাভার, দৈনিক ৯০০ টাকা",
                    "mason", 2, 900, 900, WagePeriod.DAILY, "Savar", null),
            new Case("Supermarket cashier in Banani, 15000 per month, 9am-5pm",
                    "cashier", null, 15000, 15000, WagePeriod.MONTHLY, "Banani", null),
            new Case("Warehouse loader, Narayanganj, 700 tk per day, 5 people",
                    "loader", 5, 700, 700, WagePeriod.DAILY, "Narayanganj", null),
            new Case("Garments helper lagbe Ashulia te, mashe 10000",
                    "garment-helper", null, 10000, 10000, WagePeriod.MONTHLY, "Ashulia", null),
            new Case("Kitchen helper for a restaurant in Mohammadpur, 9000 monthly",
                    "kitchen-helper", null, 9000, 9000, WagePeriod.MONTHLY, "Mohammadpur", null),
            new Case("Car driver for a family in Baridhara, 20000 a month",
                    "car-driver", null, 20000, 20000, WagePeriod.MONTHLY, "Baridhara", null),
            new Case("উত্তরায় একজন ইলেকট্রিশিয়ান দরকার, রাতের শিফট",
                    "electrician", 1, null, null, null, "Uttara", WorkShift.NIGHT),
            new Case("4 jon loader lagbe Chittagong port e",
                    "loader", 4, null, null, null, "Chattogram", null),
            new Case("A cook for our hotel in Sylhet, salary 15-18 thousand a month",
                    "cook", null, 15000, 18000, WagePeriod.MONTHLY, "Sylhet", null));

    @Autowired JobDrafts drafts;

    @Test
    void draftsHaveWhatTheSentencesSay() {
        List<String> lines = new ArrayList<>();
        int checked = 0, right = 0, fromAi = 0, invented = 0;
        for (Case c : CASES) {
            JobViews.JobDraftView draft = drafts.draft(UUID.randomUUID(), c.sentence(), Locale.ENGLISH);
            if ("AI".equals(draft.source())) fromAi++;
            List<String> wrong = new ArrayList<>();
            int[] count = {0, 0};
            check(count, wrong, "occupation", c.occupation(), draft.occupation());
            if (c.openings() != null) check(count, wrong, "openings", c.openings(), draft.openings());
            if (c.wageMin() == null) {
                if (draft.wageMin() != null || draft.wageMax() != null) {
                    invented++;
                    wrong.add("invented wage " + draft.wageMin() + "-" + draft.wageMax());
                }
            } else {
                check(count, wrong, "wageMin", c.wageMin(), draft.wageMin());
                check(count, wrong, "wageMax", c.wageMax(), draft.wageMax());
                check(count, wrong, "period", c.period(), draft.wagePeriod());
            }
            boolean place = draft.areaName() != null
                    && draft.areaName().toLowerCase(Locale.ROOT).contains(c.place().toLowerCase(Locale.ROOT));
            count[0]++;
            if (place) count[1]++; else wrong.add("place " + draft.areaName());
            if (c.shift() != null) check(count, wrong, "shift", c.shift(), draft.shift());
            boolean titles = notBlank(draft.titleBn()) && notBlank(draft.titleEn())
                    && draft.titleBn().codePoints().anyMatch(cp -> cp >= 0x0980 && cp <= 0x09FF);
            count[0]++;
            if (titles) count[1]++; else wrong.add("titles " + draft.titleBn() + " / " + draft.titleEn());
            checked += count[0];
            right += count[1];
            lines.add("%-6s %d/%d  %s%s".formatted(draft.source(), count[1], count[0], c.sentence(),
                    wrong.isEmpty() ? "" : "  -> " + String.join("; ", wrong)));
            pause();
        }
        report("M3-5 job-post assistant (Gemini + Java checks)", lines,
                "%d of %d facts right (%d %%); AI answered %d of %d; invented wages %d".formatted(right, checked,
                        percent(right, checked), fromAi, CASES.size(), invented));
        assertThat(fromAi).as("sentences the AI answered").isGreaterThanOrEqualTo(13);
        assertThat(percent(right, checked)).as("facts right, %").isGreaterThanOrEqualTo(90);
        assertThat(invented).as("drafts with a wage the sentence didn't give").isZero();
    }

    private static void check(int[] count, List<String> wrong, String what, Object expected, Object actual) {
        count[0]++;
        if (expected.equals(actual)) count[1]++;
        else wrong.add(what + " " + actual);
    }

    private static boolean notBlank(String text) {
        return text != null && !text.isBlank();
    }
}
