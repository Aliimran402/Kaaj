package app.kaaj.seeker.internal;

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
 * M3-3's evaluation set: 10 made-up things a job seeker might say about themselves (5 in Bangla, 3 in English, 2 in
 * Banglish), sent as the browser's transcript (no recording: the free tier is for made-up data, and no real voice is
 * used) through {@link VoiceProfileService}, which is the AI with the Java checks, as the app uses it. Each profile
 * draft must have the name, the main occupation, the years of experience, the wage and its period, where the person lives
 * and (when said) the shift. Required: the AI reads at least 9 of the 10, and 85 % of the checked facts are right. Off
 * by default (see {@link AiEvalSupport}). Three short guided replies also check that missing experience
 * stays unknown until the worker explicitly reports no experience.
 * <pre>
 *   .\mvnw.cmd test "-Dtest=VoiceReadEvalTests" "-Dai-eval=true"
 * </pre>
 */
@Tag("ai-eval")
@EnabledIfSystemProperty(named = "ai-eval", matches = "true")
class VoiceReadEvalTests extends AiEvalSupport {

    /** What was said. Names and places list the spellings that count ("|"), since the AI may answer in either script. */
    record Said(String language, String transcript, String names, String occupation, int years, int wageMin,
                int wageMax, WagePeriod period, String places, WorkShift shift) {}

    static final List<Said> SAID = List.of(
            new Said("bn", "আমার নাম রহিম উদ্দিন। আমি আট বছর ধরে পিকআপ চালাই, ভারী লাইসেন্স আছে। মিরপুরে থাকি। "
                    + "মাসে বিশ হাজার টাকা হলে ভালো হয়।",
                    "Rahim Uddin|রহিম উদ্দিন", "pickup-driver", 8, 20000, 20000, WagePeriod.MONTHLY, "Mirpur|মিরপুর",
                    null),
            new Said("bn", "আমি নাসরিন আক্তার, টঙ্গীতে থাকি। পাঁচ বছর গার্মেন্টসে সেলাই মেশিন অপারেটর ছিলাম, ওভারলক আর "
                    + "ফ্ল্যাটলক চালাতে পারি। বেতন বারো থেকে চৌদ্দ হাজার চাই। দিনের শিফটে কাজ করতে চাই।",
                    "Nasrin Akter|Nasrin Akhter|Nasrin Aktar|নাসরিন আক্তার", "sewing-operator", 5, 12000, 14000,
                    WagePeriod.MONTHLY, "Tongi|টঙ্গী|টঙ্গি", WorkShift.DAY),
            new Said("bn", "নাম করিম মিয়া। রাজমিস্ত্রির কাজ করি দশ বছর। সাভারে বাসা। রোজ নয়শো টাকা মজুরি চাই।",
                    "Karim Mia|Karim Miah|Karim Miya|Korim Mia|করিম মিয়া", "mason", 10, 900, 900, WagePeriod.DAILY,
                    "Savar|সাভার", null),
            new Said("bn", "আমি সুমন। তিন বছর সিকিউরিটি গার্ডের কাজ করেছি। উত্তরায় থাকি। রাতের ডিউটি করতে পারব। "
                    + "মাসে চৌদ্দ হাজার টাকা চাই।",
                    "Sumon|Suman|সুমন", "security-guard", 3, 14000, 14000, WagePeriod.MONTHLY, "Uttara|উত্তরা",
                    WorkShift.NIGHT),
            new Said("bn", "আমার নাম ফাতেমা বেগম। ছয় বছর হোটেলে বাবুর্চি ছিলাম, দেশি রান্না ভালো জানি। মোহাম্মদপুরে থাকি। "
                    + "মাসে আঠারো হাজার টাকা পেলে ভালো।",
                    "Fatema Begum|Fatima Begum|Fatema Begom|ফাতেমা বেগম", "cook", 6, 18000, 18000, WagePeriod.MONTHLY,
                    "Mohammadpur|মোহাম্মদপুর", null),
            new Said("en", "My name is Jamal Hossain. I am an electrician with seven years of house wiring work. I live in "
                    + "Badda. I want around 1,000 taka a day.",
                    "Jamal Hossain", "electrician", 7, 1000, 1000, WagePeriod.DAILY, "Badda", null),
            new Said("en", "I'm Rina Das. I worked four years as a cashier in a supermarket. I live in Dhanmondi and want "
                    + "15 to 17 thousand taka a month, day shift only.",
                    "Rina Das", "cashier", 4, 15000, 17000, WagePeriod.MONTHLY, "Dhanmondi", WorkShift.DAY),
            new Said("en", "This is Abdul Kader. I have been a delivery rider for two years and I have my own motorcycle. "
                    + "Home is in Gulshan. Expecting 22000 per month.",
                    "Abdul Kader", "delivery-rider", 2, 22000, 22000, WagePeriod.MONTHLY, "Gulshan", null),
            new Said("bn", "Amar nam Shahin Alam. Ami 5 bochor welding er kaj kori. Narayanganj e thaki. Dine 1200 taka "
                    + "chai.",
                    "Shahin Alam|শাহীন আলম|শাহিন আলম", "welder", 5, 1200, 1200, WagePeriod.DAILY,
                    "Narayanganj|নারায়ণগঞ্জ", null),
            new Said("bn", "Ami Rubel. 3 bochor loader er kaj korsi. Tejgaon e thaki. Mashe 12 hajar taka holei hobe.",
                    "Rubel|রুবেল", "loader", 3, 12000, 12000, WagePeriod.MONTHLY, "Tejgaon|তেজগাঁও", null));

    @Autowired VoiceProfileService voice;

    @Test
    void guidedInterviewKeepsUnknownExperienceSeparateFromZero() {
        UUID worker = UUID.randomUUID();
        var name = voice.read(worker, null, "My name is Sarah Miller.", "en", "fullName");
        assertThat(name.source()).isEqualTo(VoiceProfileService.Source.AI);
        assertThat(name.draft().heard()).contains("fullName").doesNotContain("experienceYears", "expectedWage");
        pause();
        var job = voice.read(worker, null, "Driver", "en", "primaryOccupation");
        assertThat(job.source()).isEqualTo(VoiceProfileService.Source.AI);
        assertThat(job.draft().primaryOccupation()).isEqualTo("driver");
        assertThat(job.draft().experienceYears()).isNull();
        pause();
        var zero = voice.read(worker, null, "No experience", "en", "experienceYears");
        assertThat(zero.source()).isEqualTo(VoiceProfileService.Source.AI);
        assertThat(zero.draft().experienceYears()).isZero();
        pause();
    }

    @Test
    void profilesHaveWhatPeopleSaid() {
        List<String> lines = new ArrayList<>();
        int checked = 0, right = 0, fromAi = 0;
        for (Said said : SAID) {
            VoiceProfileService.Result result = voice.read(UUID.randomUUID(), null, said.transcript(), said.language());
            VoiceDraft draft = result.draft();
            if (result.source() == VoiceProfileService.Source.AI) fromAi++;
            List<String> wrong = new ArrayList<>();
            int[] count = {0, 0};
            mark(count, wrong, "name", oneOf(draft.fullName(), said.names()), draft.fullName());
            mark(count, wrong, "occupation", said.occupation().equals(draft.primaryOccupation()),
                    draft.primaryOccupation());
            mark(count, wrong, "years", Integer.valueOf(said.years()).equals(draft.experienceYears()),
                    draft.experienceYears());
            mark(count, wrong, "wage", Integer.valueOf(said.wageMin()).equals(draft.expectedWageMin())
                            && Integer.valueOf(said.wageMax()).equals(draft.expectedWageMax()),
                    draft.expectedWageMin() + "-" + draft.expectedWageMax());
            mark(count, wrong, "period", said.period() == draft.wagePeriod(), draft.wagePeriod());
            mark(count, wrong, "home", oneOf(draft.homeArea(), said.places()), draft.homeArea());
            if (said.shift() != null) mark(count, wrong, "shift", draft.shifts().contains(said.shift()), draft.shifts());
            checked += count[0];
            right += count[1];
            lines.add("%-5s %d/%d  %s%s".formatted(result.source(), count[1], count[0], said.transcript(),
                    wrong.isEmpty() ? "" : "  -> " + String.join("; ", wrong)));
            pause();
        }
        report("M3-3 voice profile (Gemini + Java checks, transcripts)", lines,
                "%d of %d facts right (%d %%); AI read %d of %d".formatted(right, checked, percent(right, checked),
                        fromAi, SAID.size()));
        assertThat(fromAi).as("transcripts the AI read").isGreaterThanOrEqualTo(9);
        assertThat(percent(right, checked)).as("facts right, %").isGreaterThanOrEqualTo(85);
    }

    private static void mark(int[] count, List<String> wrong, String what, boolean ok, Object actual) {
        count[0]++;
        if (ok) count[1]++;
        else wrong.add(what + " " + actual);
    }

    /** The value contains one of the spellings, ignoring case and extra spaces ("Md. Rahim Uddin" counts). */
    private static boolean oneOf(String value, String spellings) {
        if (value == null) return false;
        String have = normal(value);
        for (String spelling : spellings.split("\\|")) {
            if (have.contains(normal(spelling))) return true;
        }
        return false;
    }

    private static String normal(String text) {
        return text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
