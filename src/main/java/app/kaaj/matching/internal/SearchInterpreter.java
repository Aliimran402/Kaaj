package app.kaaj.matching.internal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
                  boolean askArea, boolean aiUsed) {}

    private static final Pattern RADIUS = pattern("(?<![\\d.])(-?\\d+(?:\\.\\d+)?)\\s*(?:km\\b|kilomet(?:er|re)s?|কিলোমিটার|কিমি|কি\\.?মি\\.?)");
    private static final Pattern PAY = pattern("(?<![\\d.])(-?\\d[\\d,]*(?:\\.\\d+)?)\\s*(hajar|hazar|হাজার|thousand|lakh|lac|লাখ|k\\b)?");
    private static final Pattern NOT_PAY = pattern("^\\s*(?:years?|yrs?|hours?|hrs?|am\\b|pm\\b|jobs?|bochor|বছর|ঘণ্টা|টা(?!কা))");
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
        String rest = radius.replaceAll(" ");
        var places = AreaNames.find(rest, Transliteration.isBangla(rest));
        String area = places.size() == 1 ? places.getFirst().name() : null;
        if (area == null && places.isEmpty() && hints != null && hints.area() != null) {
            String candidate = ScamPatterns.normalise(hints.area()).strip();
            if (candidate.length() >= 2 && candidate.length() <= 120 && candidate.matches("[\\p{L}\\p{M} .'-]+(?: \\d{1,2})?")
                    && rest.contains(candidate.toLowerCase(Locale.ROOT))) {
                area = candidate;
            }
        }
        boolean askArea = places.size() > 1 || (area == null && !clear.contains("area")
                && has(rest, "\\b(?:in|near|around|area|elaka)\\s+\\p{L}|এলাকায়|আশেপাশে|কাছাকাছি"));
        // Avoid treating a sector number in "Mirpur 10" as salary.
        for (var place : places.reversed()) rest = rest.substring(0, place.start()) + " " + rest.substring(place.end());
        boolean daily = has(rest, "\\b(?:daily|per day|a day|dainik|roj|hajira|dine)\\b|দৈনিক|প্রতিদিন|দিনপ্রতি|দিনে(?!র)|হাজিরা");
        boolean monthly = has(rest, "\\b(?:monthly|per month|a month|mashe|mase|mashik|masik)\\b|মাসে|মাসিক|প্রতি মাস");
        WagePeriod period = daily == monthly ? null : daily ? WagePeriod.DAILY : WagePeriod.MONTHLY;
        if (!daily && !monthly && hints != null) period = hints.wagePeriod();
        Integer pay = null;
        Matcher amounts = PAY.matcher(rest);
        while (amounts.find()) {
            String number = amounts.group(1).replaceAll(",$", "");
            String mult = amounts.group(2);
            if (mult == null && NOT_PAY.matcher(rest.substring(amounts.end())).find()) continue;
            if (mult == null && number.length() < 3 && !guarantee && !daily && !monthly
                    && !has(rest, "টাকা|৳|\\b(?:tk|taka|pay|salary|wage|beton)\\b|বেতন")) continue;
            int scale = mult == null ? 1 : mult.matches("lakh|lac|লাখ") ? 100_000 : 1000;
            pay = checked(number, scale, SearchService.MAX_WAGE);
            break;
        }
        WorkShift shift = has(rest, "\\b(?:night|rater|raat|rat er|nightshift)\\b|রাতের|রাতে|নাইট") ? WorkShift.NIGHT
                : has(rest, "\\b(?:day shift|daytime|diner|din er|din shift|morning)\\b|দিনের|সকালে|ডে শিফট") ? WorkShift.DAY
                : has(rest, "flexible|ফ্লেক্সিবল") ? WorkShift.FLEXIBLE : null;
        JobType type = has(rest, "part[ -]?time|পার্ট[ -]?টাইম|খণ্ডকালীন") ? JobType.PART_TIME
                : has(rest, "full[ -]?time|ফুল[ -]?টাইম|পূর্ণকালীন") ? JobType.FULL_TIME
                : has(rest, "temporary|অস্থায়ী|osthayi") ? JobType.TEMPORARY : null;
        String occupation = occupation(rest);
        if (hints != null) {
            if (occupation == null && hints.occupation() != null && taxonomy.occupation(hints.occupation()).isPresent()) {
                occupation = hints.occupation();
            }
            if (type == null) type = hints.jobType();
            if (shift == null) shift = hints.shift();
        }
        return new Change(occupation, area, km, pay, period, guarantee, type, shift, List.copyOf(clear), reset,
                askArea, hints != null);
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
