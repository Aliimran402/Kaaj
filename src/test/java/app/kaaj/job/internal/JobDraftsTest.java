package app.kaaj.job.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import app.kaaj.job.Finding;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Taxonomy;
import org.junit.jupiter.api.Test;

/**
 * The job-post assistant (M3-5) with a fake AI. Mr Karim's sentence must give the result in §10.4 with or without the
 * AI: both languages, 2 openings, Tongi, Tk 16,000–20,000 a month, 08:00–18:00, the questions, and the 10-hour day flagged.
 */
class JobDraftsTest {

    static final String KARIM = "2 jon pickup driver lagbe, Tongi, beton 16-20 hajar, sokal 8ta theke sondha 6ta";

    // ---------------------------------------------------------------- reading the sentence

    @Test
    void karimsSentenceGivesTheExpectedFacts() {
        SentenceFacts facts = SentenceFacts.read(KARIM);
        assertThat(facts.openings()).isEqualTo(2);
        assertThat(facts.wageMin()).isEqualTo(16_000);
        assertThat(facts.wageMax()).isEqualTo(20_000);
        assertThat(facts.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(facts.hours()).isEqualTo("08:00-18:00");
        assertThat(facts.shift()).isEqualTo(WorkShift.DAY);
        assertThat(facts.jobType()).isEqualTo(JobType.FULL_TIME);
        assertThat(facts.place()).isEqualTo("Tongi");
        assertThat(facts.mentionsHoliday()).isFalse();
    }

    @Test
    void banglaAndEnglishSentencesToo() {
        SentenceFacts bangla = SentenceFacts.read("টঙ্গীতে ৩ জন নিরাপত্তা প্রহরী দরকার, বেতন ১২০০০ টাকা, রাত ১০টা থেকে সকাল ৬টা");
        assertThat(bangla.openings()).isEqualTo(3);
        assertThat(bangla.wageMin()).isEqualTo(12_000);
        assertThat(bangla.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(bangla.hours()).isEqualTo("22:00-06:00");
        assertThat(bangla.shift()).isEqualTo(WorkShift.NIGHT);
        assertThat(bangla.place()).isEqualTo("Tongi");

        SentenceFacts english = SentenceFacts.read("Need two delivery riders in Mirpur, Tk 600 per day, 9am to 5pm, Friday off");
        assertThat(english.openings()).isEqualTo(2);
        assertThat(english.wageMin()).isEqualTo(600);
        assertThat(english.wagePeriod()).isEqualTo(WagePeriod.DAILY);
        assertThat(english.jobType()).isEqualTo(JobType.FULL_TIME);   // a daily wage alone isn't temporary work
        assertThat(SentenceFacts.read("Loader needed on daily basis, Tk 700 a day").jobType()).isEqualTo(JobType.TEMPORARY);
        assertThat(english.hours()).isEqualTo("09:00-17:00");
        assertThat(english.place()).isEqualTo("Mirpur");
        assertThat(english.mentionsHoliday()).isTrue();
    }

    @Test
    void templateKeepsAStandaloneMonthlyAmountAndNeighbourhoodWhenTheAiTimesOut() {
        var draft = drafts(noAi()).draft(UUID.randomUUID(),
                "Car driver for a family in Baridhara, 20000 a month", Locale.ENGLISH);
        assertThat(draft.source()).isEqualTo("TEMPLATE");
        assertThat(draft.areaName()).isEqualTo("Baridhara");
        assertThat(draft.wageMin()).isEqualTo(20_000);
        assertThat(draft.wageMax()).isEqualTo(20_000);
        assertThat(draft.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(SentenceFacts.read("বারিধারায় গাড়িচালক লাগবে").place()).isEqualTo("Baridhara");
        assertThat(SentenceFacts.read("Cashier, 16,500 per month, 9am-5pm").wageMin()).isEqualTo(16_500);
        assertThat(SentenceFacts.read("Sales assistant, sell 15,500 a month").wageMin()).isNull();
        assertThat(SentenceFacts.read("Driver, 20000 a month in fuel costs").wageMin()).isNull();
    }

    @Test
    void workingHoursAreNotAWagePerHour() {
        SentenceFacts facts = SentenceFacts.read("দিনে ১০ ঘণ্টা কাজ, বেতন মাসে ১৫০০০ টাকা");
        assertThat(facts.wageMin()).isEqualTo(15_000);
        assertThat(facts.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(facts.otherPeriod()).isFalse();
    }

    @Test
    void aWagePerHourIsNotGuessedIntoADayOrAMonth() {
        SentenceFacts facts = SentenceFacts.read("Cleaner needed in Gulshan, Tk 150 per hour");
        assertThat(facts.otherPeriod()).isTrue();
        assertThat(facts.wageMin()).isNull();
        assertThat(facts.wagePeriod()).isNull();
    }

    // ---------------------------------------------------------------- the draft without AI (templates)

    @Test
    void karimsDraftWithoutAi() {
        JobViews.JobDraftView draft = drafts(noAi()).draft(UUID.randomUUID(), KARIM, Locale.ENGLISH);
        assertThat(draft.source()).isEqualTo("TEMPLATE");
        assertThat(draft.titleBn()).isEqualTo("পিকআপ ড্রাইভার");
        assertThat(draft.titleEn()).isEqualTo("Pickup driver");
        assertThat(draft.occupation()).isEqualTo("pickup-driver");
        assertThat(draft.openings()).isEqualTo(2);
        assertThat(draft.areaName()).isEqualTo("Tongi");
        assertThat(draft.wageMin()).isEqualTo(16_000);
        assertThat(draft.wageMax()).isEqualTo(20_000);
        assertThat(draft.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(draft.hours()).isEqualTo("08:00-18:00");
        assertThat(draft.descriptionBn()).contains("৳১৬,০০০–২০,০০০");
        assertThat(draft.descriptionEn()).contains("Tk 16,000–20,000 a month");
        assertThat(draft.questions()).extracting(JobViews.DraftQuestion::code)
                .containsExactly("overtime", "holiday", "duties");
        assertThat(draft.findings()).extracting(Finding::code).containsExactly(Finding.LONG_DAY);
        assertThat(draft.blocked()).isFalse();
    }

    @Test
    void aFeeRequestIsBlockedAndAPhoneNumberRemoved() {
        JobViews.JobDraftView draft = drafts(noAi()).draft(UUID.randomUUID(),
                "Security guard lagbe Tongi, beton 12000, registration fee 500 taka, call 01712345678", Locale.ENGLISH);
        assertThat(draft.blocked()).isTrue();
        assertThat(draft.findings()).extracting(Finding::kind).contains(Finding.Kind.BLOCK, Finding.Kind.REMOVED);
        assertThat(draft.descriptionEn()).doesNotContain("01712345678");
        assertThat(draft.occupation()).isEqualTo("security-guard");
    }

    @Test
    void tooShortTextAndTheDailyLimit() {
        JobDrafts drafts = drafts(noAi());
        assertThatThrownBy(() -> drafts.draft(UUID.randomUUID(), "x", Locale.ENGLISH))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("job.draft.text"));
        assertThatThrownBy(() -> drafts.draft(UUID.randomUUID(), "x".repeat(501), Locale.ENGLISH))
                .isInstanceOf(ApiException.class);
        UUID employer = UUID.randomUUID();
        drafts.draft(employer, KARIM, Locale.ENGLISH);
        drafts.draft(employer, KARIM, Locale.ENGLISH);
        assertThatThrownBy(() -> drafts.draft(employer, KARIM, Locale.ENGLISH))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("job.draft.limit"));
        drafts.draft(UUID.randomUUID(), KARIM, Locale.ENGLISH);   // another employer still can
    }

    // ---------------------------------------------------------------- the AI draft, checked

    @Test
    void theAiWritesTheWordsAndTheEmployersNumbersWin() {
        JobDraft answer = new JobDraft("পিকআপ ড্রাইভার", "Pickup driver",
                "টঙ্গীতে পিকআপ চালানোর কাজ। যোগাযোগ 01812345678", "Drive a pickup in Tongi.",
                "pickup driver", 3, "Tongi", 25_000, 30_000, JobDraft.Period.MONTH, "09:00-17:00",
                JobDraft.Shift.DAY, JobDraft.Type.FULL_TIME,
                List.of("Light vehicle driving", "Juggling"), List.of("professional light vehicle licence"),
                List.of("Lunch"), List.of("Is there a weekly holiday?", "Do you provide a room?"),
                List.of("sudhu chele"));
        JobViews.JobDraftView draft = drafts(ai(answer)).draft(UUID.randomUUID(), KARIM, Locale.ENGLISH);

        assertThat(draft.source()).isEqualTo("AI");
        assertThat(draft.descriptionEn()).isEqualTo("Drive a pickup in Tongi.");
        assertThat(draft.descriptionBn()).doesNotContain("01812345678");
        // the sentence said 2 people, Tk 16-20 thousand and 8 to 6: the AI's other numbers are not used
        assertThat(draft.openings()).isEqualTo(2);
        assertThat(draft.wageMin()).isEqualTo(16_000);
        assertThat(draft.wageMax()).isEqualTo(20_000);
        assertThat(draft.hours()).isEqualTo("08:00-18:00");
        // skills only from the Taxonomy; no licence document, because the employer never mentioned one
        assertThat(draft.skills()).containsExactly(new JobViews.SkillName("Light vehicle driving", "হালকা যান চালানো"));
        assertThat(draft.requiredDocuments()).isEmpty();
        assertThat(draft.findings()).extracting(Finding::code)
                .contains(Finding.CONTACT_DETAILS, Finding.UNFAIR_REQUIREMENT, Finding.LONG_DAY);
        // the AI's holiday question is already a rule question; its own other question is kept
        assertThat(draft.questions()).extracting(JobViews.DraftQuestion::code)
                .containsExactly("overtime", "holiday", "ai");
        assertThat(draft.questions().getLast().text()).isEqualTo("Do you provide a room?");
    }

    @Test
    void theAiFillsWhatTheRulesCouldNotRead() {
        JobDraft answer = new JobDraft("নিরাপত্তা প্রহরী", "Security guard", "রাতের পাহারা।", "Night watch.",
                "security guard", 1, "Uttara Sector 7", 12_000, 12_000, JobDraft.Period.MONTH, "22:00-06:00",
                JobDraft.Shift.NIGHT, JobDraft.Type.FULL_TIME, List.of(), List.of(), List.of(), List.of(), List.of());
        JobViews.JobDraftView draft = drafts(ai(answer)).draft(UUID.randomUUID(),
                "guard dorkar uttara sector 7 e, ratre duty, mash e baro hajar 12000", Locale.ENGLISH);
        assertThat(draft.occupation()).isEqualTo("security-guard");
        assertThat(draft.areaName()).isEqualTo("Uttara");          // the place list knows Uttara
        assertThat(draft.wageMin()).isEqualTo(12_000);
        assertThat(draft.hours()).isEqualTo("22:00-06:00");        // from the AI: the sentence had no clock times
        assertThat(draft.shift()).isEqualTo(WorkShift.NIGHT);
    }

    @Test
    void aWageTheEmployerNeverWroteIsDropped() {
        JobDraft answer = new JobDraft(null, "Cleaner", null, "Cleaning work.", "cleaner", null, null,
                15_000, 15_000, JobDraft.Period.MONTH, null, null, null, List.of(), List.of(), List.of(), List.of(), List.of());
        JobViews.JobDraftView draft = drafts(ai(answer)).draft(UUID.randomUUID(), "cleaner lagbe gulshan e", Locale.ENGLISH);
        assertThat(draft.wageMin()).isNull();
        assertThat(draft.wagePeriod()).isNull();
        assertThat(draft.questions()).extracting(JobViews.DraftQuestion::code).contains("wage", "hours", "openings");
    }

    @Test
    void theSameSentenceIsAnsweredFromTheCache() {
        AtomicInteger calls = new AtomicInteger();
        JobDrafter counting = (text, language) -> {
            calls.incrementAndGet();
            return Optional.empty();
        };
        JobDrafts drafts = drafts(counting);
        drafts.draft(UUID.randomUUID(), KARIM, Locale.ENGLISH);
        drafts.draft(UUID.randomUUID(), KARIM, Locale.ENGLISH);
        assertThat(calls).hasValue(2);   // a failed answer isn't kept: the AI is asked again next time
        JobDraft answer = new JobDraft(null, "Pickup driver", null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null);
        AtomicInteger aiCalls = new AtomicInteger();
        JobDrafts cached = drafts((text, language) -> {
            aiCalls.incrementAndGet();
            return Optional.of(answer);
        });
        cached.draft(UUID.randomUUID(), KARIM, Locale.ENGLISH);
        cached.draft(UUID.randomUUID(), KARIM, Locale.ENGLISH);
        assertThat(aiCalls).hasValue(1);
    }

    @Test
    void lakhGroupingAndBanglaDigits() {
        assertThat(DraftTemplate.lakh(16_000)).isEqualTo("16,000");
        assertThat(DraftTemplate.lakh(120_000)).isEqualTo("1,20,000");
        assertThat(DraftTemplate.bangla("08:00")).isEqualTo("০৮:০০");
    }

    // ---------------------------------------------------------------- fakes

    static JobDrafts drafts(JobDrafter drafter) {
        Clock clock = Clock.fixed(Instant.parse("2026-11-18T06:00:00Z"), ZoneOffset.UTC);
        return new JobDrafts(drafter, new OccupationFinder(new FakeTaxonomy()), 2, clock);
    }

    static JobDrafter noAi() {
        return (text, language) -> Optional.empty();
    }

    static JobDrafter ai(JobDraft answer) {
        return (text, language) -> Optional.of(answer);
    }

    /** A few occupations and skills, like the real StaticTaxonomy; words are found when a name or alias contains them. */
    static class FakeTaxonomy implements Taxonomy {
        record Entry(Occupation occupation, String aliases) {}

        static final List<Entry> OCCUPATIONS = List.of(
                new Entry(new Occupation("driver", "Driver", "ড্রাইভার"), "gari chalok, chalok"),
                new Entry(new Occupation("pickup-driver", "Pickup / truck driver", "পিকআপ / ট্রাক ড্রাইভার"), "pickup, truck"),
                new Entry(new Occupation("security-guard", "Security guard", "সিকিউরিটি গার্ড"), "guard, darowan, nirapotta prohori, নিরাপত্তা প্রহরী"),
                new Entry(new Occupation("cleaner", "Cleaner", "পরিচ্ছন্নতাকর্মী"), "cleaning"));
        static final List<Skill> SKILLS = List.of(
                new Skill("light-vehicle", "Light vehicle driving", "হালকা যান চালানো", List.of("driver", "pickup-driver")));

        @Override
        public List<Occupation> occupations() {
            return OCCUPATIONS.stream().map(Entry::occupation).toList();
        }

        @Override
        public List<Occupation> searchOccupations(String text) {
            String query = text.toLowerCase(Locale.ROOT);
            return OCCUPATIONS.stream()
                    .filter(e -> e.occupation().en().toLowerCase(Locale.ROOT).contains(query)
                            || e.occupation().bn().contains(query) || e.aliases().contains(query))
                    .map(Entry::occupation).toList();
        }

        @Override
        public Optional<Occupation> occupation(String code) {
            return occupations().stream().filter(o -> o.code().equals(code)).findFirst();
        }

        @Override
        public List<Skill> skills(String occupationCode, String text) {
            String query = text == null ? "" : text.toLowerCase(Locale.ROOT);
            return SKILLS.stream()
                    .filter(s -> occupationCode == null || s.occupations().contains(occupationCode))
                    .filter(s -> s.en().toLowerCase(Locale.ROOT).contains(query) || s.bn().contains(query))
                    .toList();
        }
    }
}
