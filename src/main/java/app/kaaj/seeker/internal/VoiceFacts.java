package app.kaaj.seeker.internal;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.kaaj.seeker.EducationLevel;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.Language;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.AreaNames;
import app.kaaj.shared.ScamPatterns;
import app.kaaj.shared.Taxonomy;
import app.kaaj.shared.Transliteration;

/**
 * Model: the profile facts a job seeker said in a voice note, read with plain rules in Bangla, Banglish and English.
 * It is the voice profile's reader when no AI is available (the words then come from the browser's speech
 * recognition), and it fills what the AI left out. Only what was said is taken; nothing is guessed.
 * <p>
 * Example: {@code "Amar nam Rakib Hasan. Ami 6 bochor dhore driver, pickup o chalai. Mirpur 10 e thaki, Dhaka shohore
 * kaj korte chai. Beton 18 theke 22 hajar. Diner shift. SSC pass."} gives the name, driver (main) and pickup driver,
 * 6 years, Mirpur 10 (home), Dhaka (preferred), Tk 18,000–22,000 a month, day shift and SSC.
 */
final class VoiceFacts {
    private VoiceFacts() {}

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    /** Bangla patterns are written with composed letters (য়); the text is in NFC, which splits them. Same form for both. */
    private static Pattern pattern(String regex) {
        return Pattern.compile(Normalizer.normalize(regex, Normalizer.Form.NFC), FLAGS);
    }

    private static boolean has(String text, String regex) {
        return pattern(regex).matcher(text).find();
    }

    static VoiceReading read(String transcript, Taxonomy taxonomy, boolean spokeBangla) {
        String original = ScamPatterns.normalise(transcript == null ? "" : transcript).strip();
        if (original.isEmpty()) return VoiceReading.empty("");
        String text = original.toLowerCase(Locale.ROOT);
        boolean banglaScript = Transliteration.isBangla(original);

        String phone = phone(text);
        String noPhone = PHONE.matcher(text).replaceAll(" ");
        int[] wage = wage(noPhone);
        List<String> languages = languages(text, spokeBangla);
        Areas areas = areas(noPhone, banglaScript);
        return new VoiceReading(
                original,
                name(original),
                phone,
                areas.home(),
                areas.preferred(),
                occupations(noPhone, taxonomy),
                skills(text, taxonomy, banglaScript),
                experience(noPhone),
                education(noPhone),
                languages,
                wage == null ? null : wage[0],
                wage == null ? null : wage[1],
                wage == null ? null : period(noPhone, wage[1]).name(),
                jobType(noPhone),
                shifts(noPhone));
    }

    /** A short answer belongs to the question asked. Explicit facts can also answer later questions. */
    static VoiceReading answer(String words, Taxonomy taxonomy, boolean bangla, String question) {
        if (question == null) return read(words, taxonomy, bangla);
        String input = ScamPatterns.normalise(words).strip();
        String text = input.toLowerCase(Locale.ROOT);
        VoiceReading facts = read(input, taxonomy, false);
        String name = facts.fullName();
        String home = facts.homeArea();
        String preferred = facts.preferredArea();
        Integer years = facts.experienceYears();
        List<String> shifts = facts.shifts();
        List<String> occupations = facts.occupations();
        List<String> skills = facts.skills();
        if (has(text, "গাড়ি চালাই|গাড়ি চালক|gari chalai|i drive cars") && taxonomy.occupation("driver").isPresent()) {
            occupations = List.of("driver");
        }
        if (question.equals("experienceYears") && years == null) {
            String reply = text.replaceFirst("[.!।]+$", "").strip();
            if (reply.matches("[\\p{L}\\p{M}0-9]+")) years = experience(reply + " years");
            if (reply.matches("none|never|নেই|নাই|nei|nai")) years = 0;
        }
        if (question.equals("shifts") && shifts.isEmpty()) {
            if (has(text, "^(day|din|দিন|সকাল)[.!।]?$")) shifts = List.of("DAY");
            if (has(text, "^(rat|রাত)[.!।]?$")) shifts = List.of("NIGHT");
        }
        boolean plain = years == null && shifts.isEmpty() && occupations.isEmpty() && facts.phone() == null
                && facts.expectedWageMin() == null && facts.jobType() == null && facts.educationLevel() == null
                && name == null && home == null && preferred == null && skills.isEmpty();
        if (plain && input.matches("[\\p{L}\\p{M} .'-]{2,100}") && question.equals("fullName")) name = input;
        if (plain && question.equals("skills") && input.length() <= 60) skills = List.of(input);
        if (plain && input.matches("[\\p{L}\\p{M}][\\p{L}\\p{M} 0-9'-]{1,79}")) {
            if (question.equals("homeArea")) home = input;
            if (question.equals("preferredArea")) preferred = input;
        }
        if (question.equals("preferredArea") && home != null && preferred == null && !HOME_CUE.matcher(text).find()) {
            preferred = home;
            home = null;
        }
        if (question.equals("expectedWage") && facts.expectedWageMin() == null && text.matches("[0-9,]+(\\s+.*)?")) {
            facts = read("salary " + text, taxonomy, false);
        }
        return new VoiceReading(input, name, facts.phone(), home, preferred, occupations, skills, years, facts.educationLevel(),
                facts.languages(), facts.expectedWageMin(), facts.expectedWageMax(), facts.wagePeriod(), facts.jobType(), shifts);
    }

    static VoiceReading combineAnswer(VoiceReading facts, VoiceReading model, String question) {
        VoiceReading merged = question == null ? VoiceDraft.fillGaps(model, facts) : VoiceDraft.fillGaps(facts, model);
        // A model's placeholder zero must not mark an unanswered question as heard or overwrite an earlier answer.
        Integer years = Integer.valueOf(0).equals(merged.experienceYears()) ? facts.experienceYears() : merged.experienceYears();
        // A bare workplace answer must never replace the home, even if the model put it in both fields.
        boolean workplaceOnly = "preferredArea".equals(question) && facts.homeArea() == null && facts.preferredArea() != null;
        return new VoiceReading(merged.transcript(), merged.fullName(), merged.phone(),
                workplaceOnly ? null : merged.homeArea(), merged.preferredArea(),
                merged.occupations(), merged.skills(), years, merged.educationLevel(), merged.languages(),
                merged.expectedWageMin(), merged.expectedWageMax(), merged.wagePeriod(), merged.jobType(), merged.shifts());
    }

    // ---------------------------------------------------------------- name

    private static final Pattern NAME_START = pattern(
            "(?:amar\\s+na+m|আমার\\s+নাম|my\\s+name\\s+is|my\\s+name's|i\\s+am\\s+called)\\s*"
                    + "(?:holo|hocche|hoilo|হলো|হচ্ছে|হল|is|:)?\\s*");
    private static final Set<String> NAME_STOP = Set.of("ami", "আমি", "and", "i", "i'm", "ar", "আর", "এবং", "bolchi",
            "বলছি", "boyosh", "বয়স", "age", "from", "theke", "থেকে");

    /** Name prefixes written with a full stop ("Md. Rakib Hasan", "Mst. Sumi Akter"): that stop doesn't end the name. */
    private static final Pattern NAME_PREFIX = Pattern.compile(
            "(?<![\\p{L}\\p{M}])(md|mst|mohd|mt|sk|dr|mr|mrs|ms|মো|মোছা|মোসা)\\.",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** "আমার নাম রাকিব হাসান" / "amar nam Rakib Hasan" / "my name is Md. Rakib Hasan": at most four words. */
    private static String name(String original) {
        Matcher start = NAME_START.matcher(original);
        if (!start.find()) return null;
        String rest = NAME_PREFIX.matcher(original.substring(start.end())).replaceAll("$1\u0001")
                .split("[,।.!?;\\n]", 2)[0].replace('\u0001', '.');
        List<String> words = new ArrayList<>();
        for (String word : rest.strip().split("\\s+")) {
            String bare = word.replaceAll("[^\\p{L}\\p{M}.'-]", "");
            if (bare.isEmpty() || NAME_STOP.contains(Normalizer.normalize(bare.toLowerCase(Locale.ROOT), Normalizer.Form.NFC))
                    || words.size() == 4) {
                break;
            }
            words.add(Transliteration.isBangla(bare) ? bare : capitalise(bare));
        }
        String name = String.join(" ", words);
        return name.codePointCount(0, name.length()) >= 2 ? name : null;
    }

    private static String capitalise(String word) {
        return word.isEmpty() ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1).toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- phone

    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+?88[\\s-]?)?(01[3-9](?:[\\s-]?\\d){8})(?!\\d)");

    private static String phone(String text) {
        Matcher m = PHONE.matcher(text);
        return m.find() ? m.group(1).replaceAll("[\\s-]", "") : null;
    }

    // ---------------------------------------------------------------- years of experience

    private static final Map<String, Integer> NUMBER_WORDS = numberWords();
    private static final Pattern EXPERIENCE = pattern("(?<![\\d.])(\\d{1,2}|" + String.join("|", NUMBER_WORDS.keySet())
            + ")\\s*\\+?\\s*(?:bochor|bochhor|bosor|bachar|bochorer|বছর|বছরের|years?|yrs?)(?![a-z])");
    private static final Pattern AGE_BEFORE = pattern("(?:boyo?sh?|বয়স|age|aged)\\s*(?:holo|হলো|is|:)?\\s*$");
    private static final Pattern AGE_AFTER = pattern("^\\s*(?:old|বয়সী|boyoshi)");

    /** "6 bochor" / "ছয় বছর" / "six years": not an age ("বয়স ২৫ বছর", "25 years old"). 0–60. */
    private static Integer experience(String text) {
        Matcher m = EXPERIENCE.matcher(text);
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 20), m.start());
            String after = text.substring(m.end(), Math.min(text.length(), m.end() + 12));
            if (AGE_BEFORE.matcher(before).find() || AGE_AFTER.matcher(after).find()) continue;
            if (has(after, "^\\s*(?:নয়|না[, ]|noy|na\\b)") || has(before, "\\bnot\\s*$")) continue;
            String token = m.group(1);
            Integer years = NUMBER_WORDS.containsKey(token) ? NUMBER_WORDS.get(token) : Integer.valueOf(token);
            if (years == 1 && (has(before, "(?:less than|under)\\s*$") || has(after, "^\\s*কম"))) return 0;
            if (years <= 60) return years;
        }
        if (has(text, "\\b(?:no|zero|without) (?:prior |work )?experience\\b|\\b(?:less than|under) (?:a|one|1) year\\b"
                + "|অভিজ্ঞতা (?:নেই|নাই)|এক বছরের কম|(?:oviggota|obhiggota|experience) (?:nei|nai)\\b")) return 0;
        return null;
    }

    private static Map<String, Integer> numberWords() {
        Map<String, Integer> words = new LinkedHashMap<>();
        words.put("zero", 0);
        words.put("শূন্য", 0);
        String[][] rows = {
                {"one", "ek", "এক"}, {"two", "dui", "দুই"}, {"three", "tin", "তিন"}, {"four", "char", "চার"},
                {"five", "pach", "পাঁচ"}, {"six", "choy", "ছয়"}, {"seven", "sat", "সাত"}, {"eight", "aat", "আট"},
                {"nine", "noy", "নয়"}, {"ten", "dosh", "দশ"}, {"eleven", "egaro", "এগারো"}, {"twelve", "baro", "বারো"},
                {"fifteen", "ponero", "পনেরো"}, {"twenty", "bish", "বিশ"},
        };
        int[] values = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15, 20};
        for (int i = 0; i < rows.length; i++) {
            for (String word : rows[i]) words.put(Normalizer.normalize(word, Normalizer.Form.NFC), values[i]);
        }
        return words;
    }

    // ---------------------------------------------------------------- expected wage (as in the job-post assistant)

    private static final String NUMBER = "(\\d{1,3}(?:,\\d{2,3})+|\\d+(?:\\.\\d+)?)";
    private static final String MULTIPLIER = "(k|hajar|hazar|হাজার|thousand|lakh|lac|লাখ)?";
    private static final Pattern WAGE_RANGE = pattern(
            NUMBER + "\\s*" + MULTIPLIER + "\\s*(?:-|–|to|theke|থেকে|hote|হতে)\\s*" + NUMBER + "\\s*" + MULTIPLIER);
    private static final Pattern WAGE_SINGLE = pattern(
            "(?:tk\\.?|taka|৳|beton|salary|wage|pay|বেতন|মজুরি|মাইনে)\\s*:?\\s*" + NUMBER + "\\s*" + MULTIPLIER
                    + "|" + NUMBER + "\\s*" + MULTIPLIER + "\\s*(?:tk|taka|টাকা|৳)");
    private static final Pattern WAGE_THOUSANDS = pattern(
            "(?<![\\d.,])" + NUMBER + "\\s*(k|hajar|hazar|হাজার|thousand|lakh|lac|লাখ)(?![a-z])");
    private static final int MAX_WAGE = 10_000_000;

    /** [min, max] in taka, or null. A range without a thousand-word under 100 ("6-8") is not a wage. */
    private static int[] wage(String text) {
        Matcher range = WAGE_RANGE.matcher(text);
        while (range.find()) {
            String multiplier = range.group(4) != null ? range.group(4) : range.group(2);
            double factor = factor(multiplier);
            double low = number(range.group(1)) * (range.group(2) != null ? factor(range.group(2)) : factor);
            double high = number(range.group(3)) * (range.group(4) != null ? factor(range.group(4)) : factor);
            if ((multiplier != null || high >= 100) && low > 0 && high > 0 && !yearsOrTime(text, range.end())) {
                return order((int) Math.round(low), (int) Math.round(high));
            }
        }
        Matcher single = WAGE_SINGLE.matcher(text);
        while (single.find()) {
            String number = single.group(1) != null ? single.group(1) : single.group(3);
            String multiplier = single.group(1) != null ? single.group(2) : single.group(4);
            int value = (int) Math.round(number(number) * factor(multiplier));
            if (value >= 50) return order(value, value);
        }
        Matcher thousands = WAGE_THOUSANDS.matcher(text);
        if (thousands.find()) {
            int value = (int) Math.round(number(thousands.group(1)) * factor(thousands.group(2)));
            return order(value, value);
        }
        return null;
    }

    private static boolean yearsOrTime(String text, int end) {
        String after = text.substring(end, Math.min(text.length(), end + 8));
        return pattern("^\\s*(?:(?:ta|am|pm|bochor|years?)(?![a-z])|টা(?!কা)|বছর)").matcher(after).find();
    }

    private static int[] order(int a, int b) {
        int high = Math.min(Math.max(a, b), MAX_WAGE);
        return new int[] {Math.min(Math.min(a, b), high), high};
    }

    private static double number(String text) {
        return Double.parseDouble(text.replace(",", ""));
    }

    private static double factor(String multiplier) {
        if (multiplier == null) return 1;
        return switch (multiplier) {
            case "lakh", "lac", "লাখ" -> 100_000;
            default -> 1000;
        };
    }

    /** Per day when said so and the amount fits a day's wage; otherwise per month. */
    private static WagePeriod period(String text, int amount) {
        boolean daily = has(text, "\\b(?:per day|daily|a day|dainik|roj|rojana|hajira|dine)\\b|দৈনিক|রোজ|হাজিরা|দিনে");
        return daily && amount <= 3_000 ? WagePeriod.DAILY : WagePeriod.MONTHLY;
    }

    // ---------------------------------------------------------------- home and preferred area

    private record Areas(String home, String preferred) {}

    private static final Pattern HOME_CUE = pattern(
            "thaki|থাকি|থাকেন|live|living|stay|basa|বাসা|bari|বাড়ি|from|বাসিন্দা");
    private static final Pattern PREFERRED_CUE = pattern(
            "kaj korte chai|kaj chai|কাজ করতে চাই|কাজ চাই|work in|want to work|prefer|পছন্দ|kaj korbo|কাজ করব|near|কাছে");

    /**
     * The places said, in the transcript's script. A place near "thaki" / "থাকি" / "live" is home; near "kaj korte chai"
     * / "কাজ করতে চাই" / "want to work" it is the preferred area; otherwise the first place is home, the next preferred.
     * A number right after a place is kept ("Mirpur 10").
     */
    private static Areas areas(String text, boolean banglaScript) {
        String home = null;
        String preferred = null;
        List<String> unplaced = new ArrayList<>();
        for (AreaNames.Found place : AreaNames.find(text, banglaScript)) {
            // the words of the same clause: up to a comma or full stop on both sides
            int from = Math.max(Math.max(text.lastIndexOf(',', place.start()), text.lastIndexOf('।', place.start())),
                    text.lastIndexOf('.', place.start()));
            int to = indexOfAny(text, place.end());
            String clause = text.substring(from + 1, to);
            if (home == null && HOME_CUE.matcher(clause).find()) home = place.name();
            else if (preferred == null && PREFERRED_CUE.matcher(clause).find()) preferred = place.name();
            else unplaced.add(place.name());
        }
        for (String name : unplaced) {
            if (home == null) home = name;
            else if (preferred == null && !name.equals(home)) preferred = name;
        }
        return new Areas(home, preferred);
    }

    private static int indexOfAny(String text, int from) {
        int end = text.length();
        for (char c : new char[] {',', '।', '.', '?', '!'}) {
            int at = text.indexOf(c, from);
            if (at >= 0 && at < end) end = at;
        }
        return end;
    }

    // ---------------------------------------------------------------- occupations and skills

    private static final Pattern NOT_A_LETTER = Pattern.compile("[^\\p{L}\\p{M}\\u200C\\u200D]+");
    /** Everyday words in a voice note that are never an occupation. */
    private static final Set<String> SKIP = Set.of("amar", "ami", "nam", "naam", "kaj", "kori", "pari", "korte", "chai",
            "thaki", "bochor", "bochhor", "dhore", "beton", "hajar", "taka", "salary", "years", "year", "experience",
            "work", "worked", "working", "want", "name", "live", "living", "and", "the", "from", "with", "have", "shift",
            "pass", "class", "porashuna", "lekhapora", "bangla", "english", "hindi", "diner", "rater", "shohore",
            "আমার", "আমি", "নাম", "কাজ", "করি", "পারি", "করতে", "চাই", "থাকি", "বছর", "বছরের", "ধরে", "বেতন",
            "হাজার", "টাকা", "শিফট", "পাস", "ক্লাস", "পড়াশোনা", "বাংলা", "ইংরেজি", "দিনের", "রাতের", "শহরে");

    /**
     * Each word points at the occupations {@link Taxonomy#matchOccupations} finds for it; for each word the one most
     * words point at is taken ("pickup" and "driver" → the pickup driver), so "driver" doesn't also bring the bus and car
     * drivers. The occupation most words point at comes first; at most five.
     */
    private static List<String> occupations(String text, Taxonomy taxonomy) {
        List<String> words = new ArrayList<>();
        for (String word : NOT_A_LETTER.split(text)) {
            String normal = Normalizer.normalize(word, Normalizer.Form.NFC);
            if (normal.codePointCount(0, normal.length()) >= 3 && !SKIP.contains(normal)) words.add(normal);
        }
        Map<String, Taxonomy.Occupation> byCode = new LinkedHashMap<>();
        Map<String, Integer> score = new LinkedHashMap<>();
        List<List<Taxonomy.Occupation>> perWord = new ArrayList<>();
        for (String word : words) {
            List<Taxonomy.Occupation> matches = taxonomy.matchOccupations(word);
            perWord.add(matches);
            for (Taxonomy.Occupation occupation : matches) {
                byCode.putIfAbsent(occupation.code(), occupation);
                score.merge(occupation.code(), 1, Integer::sum);
            }
        }
        Set<String> chosen = new LinkedHashSet<>();
        for (List<Taxonomy.Occupation> matches : perWord) {
            Taxonomy.Occupation best = null;
            for (Taxonomy.Occupation candidate : matches) {
                if (best == null || better(candidate, best, score, text)) best = candidate;
            }
            if (best != null) chosen.add(best.code());
        }
        List<String> ordered = new ArrayList<>(chosen);
        ordered.sort((a, b) -> Integer.compare(score.get(b), score.get(a)));   // stable: ties keep the order said
        return ordered.size() > 5 ? List.copyOf(ordered.subList(0, 5)) : List.copyOf(ordered);
    }

    private static boolean better(Taxonomy.Occupation a, Taxonomy.Occupation b, Map<String, Integer> score, String text) {
        int scoreA = score.get(a.code());
        int scoreB = score.get(b.code());
        if (scoreA != scoreB) return scoreA > scoreB;
        boolean namedA = text.contains(a.en().toLowerCase(Locale.ROOT)) || text.contains(nfc(a.bn()));
        boolean namedB = text.contains(b.en().toLowerCase(Locale.ROOT)) || text.contains(nfc(b.bn()));
        if (namedA != namedB) return namedA;
        return a.en().length() < b.en().length();
    }

    /** The Taxonomy skills whose name was said, in the transcript's script; at most 15. */
    private static List<String> skills(String text, Taxonomy taxonomy, boolean banglaScript) {
        Set<String> found = new LinkedHashSet<>();
        for (Taxonomy.Skill skill : taxonomy.skills(null, null)) {
            boolean said = text.contains(skill.en().toLowerCase(Locale.ROOT)) || text.contains(nfc(skill.bn()));
            if (said) found.add(banglaScript ? skill.bn() : skill.en());
            if (found.size() == SeekerProfile.MAX_SKILLS) break;
        }
        return List.copyOf(found);
    }

    private static String nfc(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC);
    }

    // ---------------------------------------------------------------- education, languages, shifts, job type

    /** The highest level said wins; "never went to school" only when no level was said. */
    private static String education(String text) {
        if (has(text, "\\b(?:masters?|master's|mba|m\\.?a\\.? pass)\\b|স্নাতকোত্তর|মাস্টার্স")) return EducationLevel.MASTERS.name();
        if (has(text, "\\b(?:bachelor'?s?|honou?rs|degree pass|b\\.?a\\.? pass|bsc|bss|bba)\\b|স্নাতক|অনার্স|ডিগ্রি")) {
            return EducationLevel.BACHELOR.name();
        }
        if (has(text, "\\b(?:diploma|vocational)\\b|ডিপ্লোমা|কারিগরি")) return EducationLevel.DIPLOMA.name();
        if (has(text, "\\b(?:hsc|h\\.s\\.c|inter pass|intermediate)\\b|এইচএসসি|ইন্টার")) return EducationLevel.HSC.name();
        if (has(text, "\\b(?:ssc|s\\.s\\.c|matric)\\b|এসএসসি|মেট্রিক")) return EducationLevel.SSC.name();
        if (has(text, "\\b(?:jsc|class (?:8|eight)|eight pass)\\b|জেএসসি|অষ্টম|ক্লাস ৮|ক্লাস আট")) return EducationLevel.JUNIOR.name();
        if (has(text, "\\b(?:psc|primary|class (?:5|five)|five pass)\\b|প্রাথমিক|পঞ্চম|ক্লাস ৫|ক্লাস পাঁচ")) {
            return EducationLevel.PRIMARY.name();
        }
        if (has(text, "(?:porashuna|lekhapora|পড়াশোনা|লেখাপড়া|স্কুলে)\\s*(?:kori ?ni|kori nai|korini|nai|করিনি|নাই|নেই|যাইনি)"
                + "|never went to school|no schooling")) {
            return EducationLevel.NO_FORMAL.name();
        }
        return null;
    }

    /** The languages said; Bangla too when the note was spoken in Bangla. "বাংলাদেশ" is a country, not a language. */
    private static List<String> languages(String text, boolean spokeBangla) {
        Set<Language> found = new LinkedHashSet<>();
        String withoutCountry = text.replaceAll("bangladesh|" + nfc("বাংলাদেশ"), " ");
        if (spokeBangla || has(withoutCountry, "\\bbangla\\b|\\bbengali\\b|বাংলা")) found.add(Language.BANGLA);
        if (has(withoutCountry, "\\benglish\\b|ইংরেজি|ইংলিশ")) {
            found.add(has(withoutCountry, "fluent|valo english|bhalo english|good english|ভালো ইংরেজি|ভালো ইংলিশ")
                    ? Language.ENGLISH_FLUENT : Language.ENGLISH_BASIC);
        }
        if (has(withoutCountry, "\\b(?:hindi|urdu)\\b|হিন্দি|উর্দু")) found.add(Language.HINDI_URDU);
        if (has(withoutCountry, "\\b(?:arabic|arbi)\\b|আরবি")) found.add(Language.ARABIC);
        return found.stream().map(Enum::name).toList();
    }

    private static List<String> shifts(String text) {
        List<String> shifts = new ArrayList<>();
        if (has(text, "je ?kono (?:shomoy|somoy|shift)|any ?time|any shift|flexible|যেকোনো সময়|যেকোন সময়|যেকোনো শিফট")) {
            shifts.add(WorkShift.FLEXIBLE.name());
            return shifts;
        }
        if (has(text, "\\b(?:day shift|daytime|diner|dine kaj|din shift)\\b|দিনের|দিনে কাজ|দিনের শিফট|সকালের শিফট")) {
            shifts.add(WorkShift.DAY.name());
        }
        if (has(text, "\\b(?:night shift|night|rater|rate kaj|rat shift|raat)\\b|রাতের|রাতে")) {
            shifts.add(WorkShift.NIGHT.name());
        }
        return shifts;
    }

    private static String jobType(String text) {
        if (has(text, "part[\\s-]?time|খণ্ডকালীন|পার্ট টাইম")) return JobType.PART_TIME.name();
        if (has(text, "full[\\s-]?time|ফুল টাইম|পূর্ণকালীন")) return JobType.FULL_TIME.name();
        if (has(text, "daily basis|\\bhajira\\b|হাজিরা|temporary|অস্থায়ী|day labou?r")) return JobType.TEMPORARY.name();
        return null;
    }
}
