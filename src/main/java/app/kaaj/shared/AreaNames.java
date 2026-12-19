package app.kaaj.shared;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Named localities shared by search and voice notes. A name never supplies coordinates. */
public final class AreaNames {
    private AreaNames() {}

    private record Place(String en, String bn, List<String> names) {}

    private static final List<Place> PLACES = places();
    private static final Pattern SECTOR = Pattern.compile(
            "^\\s*(\\d{1,2})(?!\\d|,\\d|\\.\\d)(?!\\s*(?:hajar|hazar|হাজার|thousand|lakh|lac|লাখ|k\\b|km|কিমি|কিলোমিটার|"
                    + "bochor|বছর|years?|hours?|টাকা|taka|days?\\b(?![ -]shift)|din\\b|দিন(?!ের)))");
    public record Found(int start, int end, String name) {}

    public static List<Found> find(String text, boolean banglaScript) {
        List<Found> found = new ArrayList<>();
        for (Place place : PLACES) {
            for (String name : place.names()) {
                boolean ascii = name.chars().allMatch(c -> c < 128);
                Matcher m = (ascii ? Pattern.compile("(?<![a-z])" + Pattern.quote(name) + "(?![a-z])")
                        : Pattern.compile(Pattern.quote(Normalizer.normalize(name, Normalizer.Form.NFC)))).matcher(text);
                while (m.find()) {
                    int end = m.end();
                    String label = banglaScript ? place.bn() : place.en();
                    Matcher number = SECTOR.matcher(text.substring(end));
                    if (number.find()) {
                        label = label + " " + number.group(1);
                        end += number.end();
                    }
                    int start = m.start();
                    if (found.stream().noneMatch(f -> start < f.end() && f.start() < m.end())) {
                        found.add(new Found(start, end, label));
                    }
                }
            }
        }
        found.sort((a, b) -> Integer.compare(a.start(), b.start()));
        return List.copyOf(found);
    }

    public static List<String> aliases(String value) {
        String text = ScamPatterns.normalise(value).strip().toLowerCase(Locale.ROOT);
        for (Place place : PLACES) {
            for (String alias : place.names()) {
                if (!text.startsWith(alias)) continue;
                String suffix = text.substring(alias.length());
                if (suffix.isEmpty() || suffix.matches(" [0-9]{1,2}")) {
                    return place.names().stream().map(name -> name + suffix).toList();
                }
            }
        }
        return List.of(text);
    }

    private static List<Place> places() {
        String[][] rows = {
                {"Tongi", "টঙ্গী", "tongi", "টঙ্গী", "টঙ্গি"}, {"Gazipur", "গাজীপুর", "gazipur", "গাজীপুর"},
                {"Board Bazar", "বোর্ড বাজার", "board bazar", "বোর্ড বাজার"}, {"Uttara", "উত্তরা", "uttara", "উত্তরা"},
                {"Mirpur", "মিরপুর", "mirpur", "মিরপুর"}, {"Dhanmondi", "ধানমন্ডি", "dhanmondi", "ধানমন্ডি"},
                {"Mohakhali", "মহাখালী", "mohakhali", "মহাখালী"}, {"Gulshan", "গুলশান", "gulshan", "গুলশান"},
                {"Banani", "বনানী", "banani", "বনানী"}, {"Baridhara", "বারিধারা", "baridhara", "বারিধারা"}, {"Badda", "বাড্ডা", "badda", "বাড্ডা"},
                {"Motijheel", "মতিঝিল", "motijheel", "মতিঝিল"}, {"Farmgate", "ফার্মগেট", "farmgate", "ফার্মগেট"},
                {"Tejgaon", "তেজগাঁও", "tejgaon", "তেজগাঁও"}, {"Mohammadpur", "মোহাম্মদপুর", "mohammadpur", "মোহাম্মদপুর"},
                {"Jatrabari", "যাত্রাবাড়ী", "jatrabari", "যাত্রাবাড়ী"}, {"Khilgaon", "খিলগাঁও", "khilgaon", "খিলগাঁও"},
                {"Rampura", "রামপুরা", "rampura", "রামপুরা"}, {"Savar", "সাভার", "savar", "সাভার"},
                {"Ashulia", "আশুলিয়া", "ashulia", "আশুলিয়া"}, {"Keraniganj", "কেরানীগঞ্জ", "keraniganj", "কেরানীগঞ্জ"},
                {"Narayanganj", "নারায়ণগঞ্জ", "narayanganj", "নারায়ণগঞ্জ"}, {"Old Dhaka", "পুরান ঢাকা", "old dhaka", "puran dhaka", "পুরান ঢাকা"},
                {"Dhaka", "ঢাকা", "dhaka", "ঢাকা"}, {"Chattogram", "চট্টগ্রাম", "chattogram", "chittagong", "চট্টগ্রাম"},
                {"Sylhet", "সিলেট", "sylhet", "সিলেট"}, {"Rajshahi", "রাজশাহী", "rajshahi", "রাজশাহী"},
                {"Khulna", "খুলনা", "khulna", "খুলনা"}, {"Cumilla", "কুমিল্লা", "cumilla", "comilla", "কুমিল্লা"},
                {"Bogura", "বগুড়া", "bogura", "bogra", "বগুড়া"},
        };
        List<Place> places = new ArrayList<>();
        for (String[] row : rows) {
            List<String> names = List.of(row).subList(2, row.length).stream()
                    .map(name -> Normalizer.normalize(name, Normalizer.Form.NFC)).toList();
            places.add(new Place(row[0], Normalizer.normalize(row[1], Normalizer.Form.NFC), names));
        }
        // a longer name first, so "old dhaka" wins over "dhaka" and "board bazar" is one place
        places.sort((a, b) -> Integer.compare(b.names().getFirst().length(), a.names().getFirst().length()));
        return places;
    }
}
