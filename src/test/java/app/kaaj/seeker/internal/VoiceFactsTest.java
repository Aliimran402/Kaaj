package app.kaaj.seeker.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Taxonomy;
import org.junit.jupiter.api.Test;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.util.json.schema.JsonSchemaGenerator;
import tools.jackson.databind.json.JsonMapper;

/** The voice profile's rules (no AI) and the checks on what is suggested. Plain Java: no database, no Spring. */
class VoiceFactsTest {

    @Test
    void promptAndValidatorBothAllowUnspokenNumbersToBeNull() {
        var mapper = JsonMapper.builder().build();
        for (String schema : List.of(JsonSchemaGenerator.generateForType(VoiceReading.class),
                new BeanOutputConverter<>(VoiceReading.class).getJsonSchema())) {
            var fields = mapper.readTree(schema).get("properties");
            for (String field : List.of("experienceYears", "expectedWageMin", "expectedWageMax")) {
                assertThat(fields.get(field).get("type")).as(field)
                        .isEqualTo(mapper.readTree("[\"integer\", \"null\"]"));
            }
        }
    }

    @Test
    void onlyExplicitZeroExperienceIsHeard() {
        for (String text : List.of("0", "০", "zero", "none", "No prior experience", "Less than one year",
                "আমার অভিজ্ঞতা নেই", "শূন্য বছর", "experience nai")) {
            assertThat(VoiceFacts.answer(text, TAXONOMY, false, "experienceYears").experienceYears()).as(text).isZero();
        }
        assertThat(VoiceFacts.answer("Mirpur 10", TAXONOMY, false, "experienceYears").experienceYears()).isNull();
    }

    /** A few occupations; a word matches a name that contains it or that it contains ("ইলেকট্রিশিয়ানের"). */
    static final Taxonomy TAXONOMY = new Taxonomy() {
        final List<Occupation> all = List.of(
                new Occupation("driver", "Driver", "ড্রাইভার"),
                new Occupation("pickup-driver", "Pickup / truck driver", "পিকআপ / ট্রাক ড্রাইভার"),
                new Occupation("electrician", "Electrician", "ইলেকট্রিশিয়ান"),
                new Occupation("cook", "Cook", "বাবুর্চি"),
                new Occupation("cleaner", "Cleaner", "পরিচ্ছন্নতাকর্মী"));
        final List<Skill> skills = List.of(
                new Skill("route-dhaka", "Route knowledge – Dhaka", "রুট জ্ঞান – ঢাকা", List.of("driver")),
                new Skill("house-cleaning", "House cleaning", "ঘর পরিষ্কার", List.of("cleaner")),
                new Skill("bangla-cooking", "Bangladeshi cooking", "দেশি রান্না", List.of("cook")));

        @Override public List<Occupation> occupations() { return all; }

        @Override public List<Occupation> searchOccupations(String text) {
            return all.stream().filter(o -> o.en().toLowerCase().contains(text) || o.bn().contains(text)).toList();
        }

        @Override public List<Occupation> matchOccupations(String word) {
            String w = word.toLowerCase();
            return all.stream().filter(o -> o.en().toLowerCase().contains(w) || o.bn().contains(w)
                    || w.contains(o.bn()) || (w.length() > 4 && w.contains(o.en().toLowerCase()))).toList();
        }

        @Override public Optional<Occupation> occupation(String code) {
            return all.stream().filter(o -> o.code().equals(code)).findFirst();
        }

        @Override public List<Skill> skills(String occupationCode, String text) { return skills; }
    };

    static VoiceDraft read(String said, boolean spokeBangla) {
        return VoiceDraft.from(VoiceFacts.read(said, TAXONOMY, spokeBangla), TAXONOMY);
    }

    @Test
    void readsABanglishVoiceNote() {
        VoiceDraft draft = read("Amar nam Rakib Hasan. Ami 6 bochor dhore driver, pickup o chalai. Mirpur 10 e thaki, "
                + "Dhaka shohore kaj korte chai. Beton 18 theke 22 hajar. Diner shift. SSC pass. Mobile 01712-345678.", true);

        assertThat(draft.fullName()).isEqualTo("Rakib Hasan");
        assertThat(draft.primaryOccupation()).isEqualTo("pickup-driver");
        assertThat(draft.experienceYears()).isEqualTo(6);
        assertThat(draft.homeArea()).isEqualTo("Mirpur 10");
        assertThat(draft.preferredArea()).isEqualTo("Dhaka");
        assertThat(draft.expectedWageMin()).isEqualTo(18_000);
        assertThat(draft.expectedWageMax()).isEqualTo(22_000);
        assertThat(draft.wagePeriod()).isEqualTo(WagePeriod.MONTHLY);
        assertThat(draft.shifts()).containsExactly(WorkShift.DAY);
        assertThat(draft.educationLevel()).isEqualTo(EducationLevel.SSC);
        assertThat(draft.languages()).containsExactly(Language.BANGLA);
        assertThat(draft.phone()).isEqualTo("01712345678");
    }

    @Test
    void readsABanglaVoiceNoteAndDoesNotTakeTheAgeForExperience() {
        VoiceDraft draft = read("আমার নাম মোঃ রাকিব হাসান। আমার বয়স ২৮ বছর। আমি ছয় বছর ধরে ইলেকট্রিশিয়ানের কাজ করি। "
                + "আমি উত্তরায় থাকি। বেতন ২০ হাজার টাকা চাই। রাতের শিফটে কাজ করতে পারি। এইচএসসি পাস।", true);

        assertThat(draft.fullName()).isEqualTo("মোঃ রাকিব হাসান");
        assertThat(draft.experienceYears()).isEqualTo(6);
        assertThat(draft.primaryOccupation()).isEqualTo("electrician");
        assertThat(draft.homeArea()).isEqualTo("উত্তরা");
        assertThat(draft.expectedWageMin()).isEqualTo(20_000);
        assertThat(draft.shifts()).containsExactly(WorkShift.NIGHT);
        assertThat(draft.educationLevel()).isEqualTo(EducationLevel.HSC);
        assertThat(draft.languages()).containsExactly(Language.BANGLA);
    }

    @Test
    void readsAnEnglishVoiceNote() {
        VoiceDraft draft = read("Hi, my name is Sumi Akter. I have worked as a cook for 4 years and I can also work "
                + "as a cleaner, house cleaning too. I live in Savar. I want to work in Ashulia, part time, day shift. Salary 12000 taka per "
                + "month. I studied up to class 8. I speak Bangla and a little English.", false);

        assertThat(draft.fullName()).isEqualTo("Sumi Akter");
        assertThat(draft.primaryOccupation()).isEqualTo("cook");
        assertThat(draft.otherOccupations()).containsExactly("cleaner");
        assertThat(draft.skills()).containsExactly("House cleaning");
        assertThat(draft.experienceYears()).isEqualTo(4);
        assertThat(draft.homeArea()).isEqualTo("Savar");
        assertThat(draft.preferredArea()).isEqualTo("Ashulia");
        assertThat(draft.jobType()).isEqualTo(JobType.PART_TIME);
        assertThat(draft.shifts()).containsExactly(WorkShift.DAY);
        assertThat(draft.expectedWageMin()).isEqualTo(12_000);
        assertThat(draft.educationLevel()).isEqualTo(EducationLevel.JUNIOR);
        assertThat(draft.languages()).containsExactly(Language.BANGLA, Language.ENGLISH_BASIC);
    }

    @Test
    void aDailyWageAndDayLabour() {
        VoiceDraft draft = read("ami rajmistri, dine 700 taka hajira te kaj kori", true);
        assertThat(draft.expectedWageMin()).isEqualTo(700);
        assertThat(draft.wagePeriod()).isEqualTo(WagePeriod.DAILY);
        assertThat(draft.jobType()).isEqualTo(JobType.TEMPORARY);
    }

    @Test
    void aFullStopAfterMdOrMstStaysInTheName() {
        // Found in the browser: "Md. Rakib Hasan" was read as "Md"
        assertThat(read("Amar nam Md. Rakib Hasan. Ami driver.", true).fullName()).isEqualTo("Md. Rakib Hasan");
        assertThat(read("My name is MST. Sumi Akter. I sew.", false).fullName()).isEqualTo("Mst. Sumi Akter");
        assertThat(read("আমার নাম মো. করিম মিয়া। আমি রাজমিস্ত্রি।", true).fullName()).isEqualTo("মো. করিম মিয়া");
        assertThat(read("Amar nam Rakib. Ami driver.", true).fullName()).as("other full stops still end it")
                .isEqualTo("Rakib");
    }

    @Test
    void takesNothingThatWasNotSaid() {
        VoiceDraft draft = read("hello, hello, testing", false);
        assertThat(draft.heard()).isEmpty();
        assertThat(draft.notHeard()).contains("fullName", "primaryOccupation", "experienceYears", "expectedWage");
        assertThat(read("Amar boyosh 25 bochor", true).experienceYears()).as("an age, not experience").isNull();
        assertThat(read("I am 30 years old", false).experienceYears()).as("an age, not experience").isNull();
        assertThat(read("", true).heard()).isEmpty();
    }

    @Test
    void anAiAnswerIsCheckedAndItsGapsAreFilledByTheRules() {
        VoiceReading ai = new VoiceReading("…", "  Rakib   Hasan ", "12345", null, "x".repeat(200),
                List.of("ELECTRICIAN", "astronaut", "ড্রাইভার"), List.of("Wiring", " wiring ", ""), 99, "ssc",
                List.of("bangla", "klingon"), 30_000, 20_000, "per hour", "full_time", List.of("night", "evening"));
        VoiceReading rules = VoiceFacts.read("Mirpur e thaki, 5 bochor", TAXONOMY, true);

        VoiceDraft draft = VoiceDraft.from(VoiceDraft.fillGaps(ai, rules), TAXONOMY);
        assertThat(draft.fullName()).isEqualTo("Rakib Hasan");
        assertThat(draft.phone()).as("not a mobile number").isNull();
        assertThat(draft.homeArea()).as("from the rules").isEqualTo("Mirpur");
        assertThat(draft.preferredArea()).as("too long").isNull();
        assertThat(draft.primaryOccupation()).isEqualTo("electrician");
        assertThat(draft.otherOccupations()).containsExactly("driver");
        assertThat(draft.skills()).containsExactly("Wiring");
        assertThat(draft.experienceYears()).as("out of range").isNull();
        assertThat(draft.educationLevel()).isEqualTo(EducationLevel.SSC);
        assertThat(draft.languages()).containsExactly(Language.BANGLA);
        assertThat(draft.expectedWageMin()).isEqualTo(20_000);
        assertThat(draft.expectedWageMax()).isEqualTo(30_000);
        assertThat(draft.wagePeriod()).as("unknown period: monthly").isEqualTo(WagePeriod.MONTHLY);
        assertThat(draft.jobType()).isEqualTo(JobType.FULL_TIME);
        assertThat(draft.shifts()).containsExactly(WorkShift.NIGHT);
    }

    @Test
    void onlyAWavOfAtMostNinetySecondsIsRead() {
        VoiceProfileService.checkAudio(wav(60));
        assertThatThrownBy(() -> VoiceProfileService.checkAudio(wav(100)))
                .isInstanceOf(ApiException.class).hasMessage("voice.audio.too-long");
        assertThatThrownBy(() -> VoiceProfileService.checkAudio("OggS not a wav at all, not at all, no".getBytes(StandardCharsets.US_ASCII)))
                .hasMessage("voice.audio.wrong-type");
        assertThatThrownBy(() -> VoiceProfileService.checkAudio(new byte[VoiceProfileService.MAX_BYTES + 1]))
                .hasMessage("voice.audio.too-large");
    }

    /** A silent 16 kHz mono 16-bit WAV of the given length (8 kHz for 100 s, so it stays under 3 MB). */
    static byte[] wav(int seconds) {
        int rate = seconds > 90 ? 8000 : 16_000;
        int dataBytes = seconds * rate * 2;
        ByteBuffer header = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + dataBytes)
                .put("WAVE".getBytes(StandardCharsets.US_ASCII)).put("fmt ".getBytes(StandardCharsets.US_ASCII))
                .putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2)
                .putShort((short) 2).putShort((short) 16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(dataBytes);
        return header.array();
    }
}
