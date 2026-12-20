package app.kaaj.matching.internal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.AreaNames;
import app.kaaj.shared.ScamPatterns;
import app.kaaj.shared.Taxonomy;
import app.kaaj.shared.Transliteration;

/** One edit to a search. The browser owns the conversation and only commits resolved edits to the URL. */
final class SearchInterpreter {
    record Hints(String occupation, String area, WorkShift shift, JobType jobType, WagePeriod wagePeriod) {}
    record Change(String occupation, String area, Integer radiusKm, Integer wageMin, WagePeriod wagePeriod,
                  boolean guaranteed, JobType jobType, WorkShift shift, List<String> clear, boolean reset,
                  boolean askArea, boolean aiUsed, List<WorkShift> shiftOptions, List<JobType> jobTypeOptions) {}

    private static final Map<WorkShift, Pattern> SHIFTS = Map.of(
            WorkShift.NIGHT, pattern("\\b(?:night|rater|raat|rat er|nightshift)(?:[ -]shifts?)?\\b|(?:রাতের|রাতে|নাইট)(?: ?শিফটে?)?"),
            WorkShift.DAY, pattern("\\b(?:day[ -]shifts?|daytime|diner|din er|din shift|morning)\\b|দিনের|সকালে|ডে ?শিফট"),
            WorkShift.FLEXIBLE, pattern("\\bflexible\\b|ফ্লেক্সিবল"));
    private static final Map<JobType, Pattern> TYPES = Map.of(
            JobType.PART_TIME, pattern("\\bpart[ -]?time\\b|পার্ট[ -]?টাইম|খণ্ডকালীন"),
            JobType.FULL_TIME, pattern("\\bfull[ -]?time\\b|ফুল[ -]?টাইম|পূর্ণকালীন"),
            JobType.TEMPORARY, pattern("\\b(?:temporary|osthayi)\\b|অস্থায়ী"));
    private static final Pattern EXCLUDE_BEFORE = pattern(
            "\\b(?:no|not|without|except|avoid|exclude|remove|don['’]?t want|do not want|instead of)\\s+(?:(?:a|the|any|in|near|tk|taka)\\s+)?৳?\\s*$");
    private static final Pattern EXCLUDE_AFTER = pattern(
            "^\\s*(?:shifts?\\s+|শিফটে?\\s*|টাকা\\s*|taka\\s+)?(?:কাজ\\s+(?:করতে\\s+)?)?"
                    + "(?:চাই\\s*না|না|নয়|বাদ|লাগবে না|(?:chai\\s+)?na|noy|bad dao)(?![\\p{L}\\p{M}])");
    private static final Pattern RADIUS = pattern("(?<![\\d.])(-?\\d+(?:\\.\\d+)?)\\s*(?:km\\b|kilomet(?:er|re)s?|কিলোমিটার|কিমি|কি\\.?মি\\.?)");
    private static final String CLOCK = "(?:[01]?\\d|2[0-3])(?::[0-5]\\d)?(?:\\s*(?:am|pm|টা(?!কা)))?";
    private static final Pattern SCHEDULE = pattern("(?<![\\d.,])" + CLOCK + "\\s*(?:to|[-–]|থেকে|theke)\\s*"
            + CLOCK + "(?![\\d.,]\\d|\\d|\\s*(?:k\\b|thousand|hajar|hazar|হাজার|taka|tk|টাকা|৳))");
    private static final Pattern PAY = pattern("(?<![\\d.])(-?\\d[\\d,]*(?:\\.\\d+)?)(?:\\s*(hajar|hazar|হাজার|thousand|lakh|lac|লাখ|k\\b))?");
    private static final Pattern NOT_PAY = pattern("^\\s*(?:-\\s*)?(?:years?|yrs?|hours?|hrs?|days?\\b(?![ -]shift)|din\\b|"
            + "am\\b|pm\\b|jobs?|bochor|বছর|ঘণ্টা|দিন(?!ের)|টা(?!কা)|:\\d{2})");
    private static final Pattern CORRECTION = pattern("(?:make (?:it|that)|actually|instead|বরং)\\s*(?:at least|minimum|tk|৳)?\\s*$");
    private static final Pattern PAY_BEFORE = pattern("(?:৳|\\b(?:tk\\.?|taka|pay|salary|wage|beton|minimum|at least)|বেতন|মজুরি|কমপক্ষে|অন্তত)\\s*:?\\s*$");
    private static final Pattern PAY_AFTER = pattern("^\\s*(?:টাকা|৳|tk\\b|taka\\b|per (?:day|month)\\b|daily\\b|monthly\\b)");
    private static final Pattern WORDS = Pattern.compile("[^\\p{L}\\p{M}]+");
    private static final Set<String> SKIP = Set.of("want", "need", "job", "jobs", "work", "looking", "near",
            "from", "with", "any", "day", "night", "shift", "time", "part", "full", "হাজার", "কাজ", "কাজের", "চাই",
            "দিনের", "রাতের", "শিফট", "আমি", "kaj", "chai", "diner", "rater", "taka", "hajar", "mashe", "remove",
            "pay", "clear", "area", "salary", "daily", "monthly", "within", "instead", "start", "over", "temporary",
            "flexible", "minimum", "guaranteed", "only", "show", "বাদ", "দিন", "দেখাও", "মধ্যে", "টাকা", "বেতন");
    private static final String ANY = "(?:any|remove|clear|no|without|বাদ দিন|যে ?কোনো|যেকোন|jekono|bad dao)\\s*";
    private static final String DROP = "\\s*(?:বাদ|লাগবে না|বাদ দিন|bad dao|remove)";
    private final Taxonomy taxonomy;

    SearchInterpreter(Taxonomy taxonomy) {
        this.taxonomy = taxonomy;
    }

    Change parse(String input, Hints hints) {
        String text = ScamPatterns.normalise(input).strip().toLowerCase(Locale.ROOT);
        var clear = new ArrayList<String>();
        remove(text, clear, "occupation", "occupation|category|job role|পেশা|পদের ধরন|pesha");
        remove(text, clear, "area", "location|area|place|এলাকা|জায়গা|elaka");
        remove(text, clear, "radiusKm", "distance|radius|দূরত্ব|durotto");
        remove(text, clear, "wageMin", "pay|salary|wage|বেতন|মজুরি|beton");
        remove(text, clear, "jobType", "job type|কাজের ধরন");
        remove(text, clear, "shift", "shift|শিফট|পালা");
        boolean reset = has(text, "start over|clear all|reset|নতুন করে|সব বাদ|আবার শুরু|notun kore");
        boolean guarantee = has(text, "at least|minimum|guaranteed|no less|not below|কম নয়|kom\\s*(?:pok[kh]*e|holeo)|কমপক্ষে|অন্তত|ন্যূনতম|নিশ্চিত");
        Matcher radius = RADIUS.matcher(text);
        Integer km = radius.find() ? checked(radius.group(1), 1, SearchService.MAX_RADIUS_KM) : null;
        String rest = SCHEDULE.matcher(radius.replaceAll(" ")).replaceAll(" ");
        var places = AreaNames.find(rest, Transliteration.isBangla(rest));
        var wanted = new LinkedHashSet<String>();
        for (var place : places) {
            if (!excluded(rest, place.start(), place.end())) wanted.add(place.name());
        }
        String area = wanted.size() == 1 ? wanted.getFirst() : null;
        if (area == null && places.isEmpty() && hints != null && hints.area() != null) {
            String candidate = ScamPatterns.normalise(hints.area()).strip();
            if (candidate.length() >= 2 && candidate.length() <= 120 && candidate.matches("[\\p{L}\\p{M} .'-]+(?: \\d{1,2})?")
                    && mentioned(rest, candidate.toLowerCase(Locale.ROOT))) {
                area = candidate;
            }
        }
        boolean askArea = area == null && !clear.contains("area") && (!places.isEmpty()
                || has(rest, "\\b(?:in|near|around|area|elaka)\\s+\\p{L}|এলাকায়|আশেপাশে|কাছাকাছি"));
        // Avoid treating a sector number in "Mirpur 10" as salary.
        for (var place : places.reversed()) rest = rest.substring(0, place.start()) + " " + rest.substring(place.end());
        boolean daily = has(rest, "\\b(?:daily|per day|a day|dainik|roj|hajira|dine)\\b|দৈনিক|প্রতিদিন|দিনপ্রতি|দিনে(?!র)|হাজিরা");
        boolean monthly = has(rest, "\\b(?:monthly|per month|a month|mashe|mase|mashik|masik)\\b|মাসে|মাসিক|প্রতি মাস");
        WagePeriod period = daily == monthly ? null : daily ? WagePeriod.DAILY : WagePeriod.MONTHLY;
        if (!daily && !monthly && hints != null) period = hints.wagePeriod();
        Integer pay = pay(rest);
        var shift = choose(rest, WorkShift.class, SHIFTS, hints == null ? null : hints.shift());
        var type = choose(rest, JobType.class, TYPES, hints == null ? null : hints.jobType());
        if (shift.value() != null && SHIFTS.get(shift.value()).matcher(rest).find()) clear.remove("shift");
        if (type.value() != null && TYPES.get(type.value()).matcher(rest).find()) clear.remove("jobType");
        String occupation = occupation(rest);
        if (occupation == null && hints != null && hints.occupation() != null && taxonomy.occupation(hints.occupation()).isPresent()) {
            occupation = hints.occupation();
        }
        return new Change(occupation, area, km, pay, period, guarantee, type.value(), shift.value(), List.copyOf(clear), reset,
                askArea, hints != null, shift.options(), type.options());
    }

    /** Prefer an amount with a pay cue over an unrelated number. Keep bare amounts for short follow-ups. */
    private static Integer pay(String rest) {
        Integer pay = null;
        boolean explicit = false;
        Matcher amounts = PAY.matcher(rest);
        while (amounts.find()) {
            String number = amounts.group(1).replaceAll(",$", "");
            String mult = amounts.group(2);
            String before = rest.substring(0, amounts.start());
            String after = rest.substring(amounts.end());
            if (excluded(rest, amounts.start(), amounts.end()) || (mult == null && NOT_PAY.matcher(after).find())) continue;
            boolean money = mult != null || PAY_BEFORE.matcher(before).find() || PAY_AFTER.matcher(after).find();
            if (!money && number.length() < 3) continue;
            // The upper bound of an ordinary range is not a correction to its minimum.
            if (pay != null && !CORRECTION.matcher(before).find()
                    && (explicit || !money || has(before, "\\d\\s*(?:to|[-–]|থেকে|theke)\\s*$"))) continue;
            int scale = mult == null ? 1 : mult.matches("lakh|lac|লাখ") ? 100_000 : 1000;
            pay = checked(number, scale, SearchService.MAX_WAGE);
            explicit = money;
        }
        return pay;
    }

    private static boolean excluded(String text, int start, int end) {
        return EXCLUDE_BEFORE.matcher(text).region(0, start).find() || EXCLUDE_AFTER.matcher(text).region(end, text.length()).find();
    }

    private static boolean mentioned(String text, String candidate) {
        int start = text.indexOf(candidate);
        return start >= 0 && !excluded(text, start, start + candidate.length());
    }

    private record Choice<T>(T value, List<T> options) {}

    /** A model hint may fill a gap, but must never reintroduce a rejected option. */
    private static <T extends Enum<T>> Choice<T> choose(String text, Class<T> kind, Map<T, Pattern> terms, T hint) {
        var wanted = EnumSet.noneOf(kind);
        var rejected = EnumSet.noneOf(kind);
        for (var entry : terms.entrySet()) {
            Matcher match = entry.getValue().matcher(text);
            while (match.find()) {
                if (excluded(text, match.start(), match.end())) rejected.add(entry.getKey());
                else wanted.add(entry.getKey());
            }
        }
        if (wanted.isEmpty() && rejected.isEmpty()) return new Choice<>(hint, List.of());
        wanted.removeAll(rejected);
        if (wanted.size() == 1) return new Choice<>(wanted.iterator().next(), List.of());
        if (wanted.isEmpty()) wanted = EnumSet.complementOf(rejected);
        return new Choice<>(null, List.copyOf(wanted));
    }

    private String occupation(String text) {
        Map<Taxonomy.Occupation, Integer> matches = new HashMap<>();
        for (String word : WORDS.split(text)) {
            if (word.length() < 3 || SKIP.contains(word)) continue;
            for (var item : taxonomy.matchOccupations(word)) matches.merge(item, 1, Integer::sum);
        }
        return matches.keySet().stream()
                .sorted(Comparator.<Taxonomy.Occupation>comparingInt(matches::get).reversed()
                        .thenComparingInt(o -> o.en().length()).thenComparing(Taxonomy.Occupation::code))
                .map(Taxonomy.Occupation::code).findFirst().orElse(null);
    }

    private static int checked(String value, int factor, int max) {
        if (!value.matches("(?:\\d+|\\d{1,3}(?:,\\d{2,3})+)(?:\\.\\d+)?")) throw ApiException.badRequest("search.amount.invalid");
        try {
            int amount = new BigDecimal(value.replace(",", "")).multiply(BigDecimal.valueOf(factor)).intValueExact();
            if (amount >= 1 && amount <= max) return amount;
        } catch (ArithmeticException invalid) {
            // Not a whole number, or too large to fit.
        }
        throw ApiException.badRequest("search.amount.invalid");
    }

    private static void remove(String text, List<String> clear, String key, String names) {
        if (has(text, ANY + "(?:" + names + ")|(?:" + names + ")" + DROP)) clear.add(key);
    }

    private static Pattern pattern(String regex) {
        return Pattern.compile(java.text.Normalizer.normalize(regex, java.text.Normalizer.Form.NFC));
    }

    private static boolean has(String text, String regex) {
        return pattern(regex).matcher(text).find();
    }
}
