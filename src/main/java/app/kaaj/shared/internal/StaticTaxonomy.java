package app.kaaj.shared.internal;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import app.kaaj.shared.Taxonomy;
import app.kaaj.shared.Transliteration;
import org.springframework.stereotype.Component;

/**
 * The starting list of occupations and skills, kept in code: about 40 common blue-collar occupations in Bangladesh
 * and the skills that go with them. Small enough to search in memory. Codes never change once used (profiles store
 * them); names may be improved at any time.
 */
@Component
class StaticTaxonomy implements Taxonomy {

    /**
     * An occupation with the extra words people type for it (Banglish, other spellings), and every word of its names
     * and aliases as a search {@link Term}.
     */
    private record Entry(Occupation occupation, String aliases, List<Term> terms) {
        boolean matches(String text) {
            return contains(occupation.en(), text) || contains(occupation.bn(), text) || contains(aliases, text);
        }

        boolean matchesWord(String word, Set<String> wordTrigrams) {
            return terms.stream().anyMatch(term -> term.matches(word, wordTrigrams));
        }
    }

    /**
     * One word of an occupation's names or aliases ("driver", "ড্রাইভার", "chalok"), with the trigrams of its spelling
     * key ({@link #spellingKey}) for spelling-tolerant search.
     */
    private record Term(String word, Set<String> trigrams) {
        static Term of(String word) {
            return new Term(word, Trigrams.of(spellingKey(word)));
        }

        /**
         * The same word; a longer one it starts ("driv", "ড্রাইভ": 4 letters or more, so "car" doesn't find carpenters);
         * the word with an ending ("drivers", "ড্রাইভারের"); or nearly the same spelling (see {@link #SIMILAR}).
         */
        boolean matches(String query, Set<String> queryTrigrams) {
            if (word.equals(query)) return true;
            if (query.length() >= 4 && word.startsWith(query)) return true;
            if (word.length() >= 4 && query.startsWith(word) && query.length() - word.length() <= 4) return true;
            return queryTrigrams.size() >= 5 && trigrams.size() >= 4
                    && Trigrams.similarity(queryTrigrams, trigrams) >= SIMILAR;
        }
    }

    /**
     * How alike two spelling keys must be (trigram similarity, 0 to 1) to count as the same word. 0.45 accepts
     * "draiver" for "driver" (0.5) and for ড্রাইভার ("draibar", 0.45) and "electrishan" for "electrician" (0.53), and
     * keeps "rider" away from "driver" (0.08).
     */
    static final double SIMILAR = 0.45;

    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{M}\\p{N}\\u200C\\u200D]+");

    private static Entry occupation(String code, String en, String bn, String aliases) {
        Map<String, Term> terms = new LinkedHashMap<>();
        for (String word : words(en + " " + bn + " " + aliases)) terms.computeIfAbsent(word, Term::of);
        return new Entry(new Occupation(code, en, bn), aliases, List.copyOf(terms.values()));
    }

    private static final List<Entry> OCCUPATIONS = List.of(
            occupation("driver", "Driver", "ড্রাইভার", "gari chalok, chalok, driving"),
            occupation("car-driver", "Private car driver", "প্রাইভেট কার ড্রাইভার", "car driver, private car"),
            occupation("pickup-driver", "Pickup / truck driver", "পিকআপ / ট্রাক ড্রাইভার", "pickup, truck, covered van"),
            occupation("bus-driver", "Bus driver", "বাস ড্রাইভার", "bus, minibus"),
            occupation("delivery-rider", "Delivery rider", "ডেলিভারি রাইডার", "rider, bike, motorcycle, delivery boy"),
            occupation("delivery-man", "Delivery man", "ডেলিভারি ম্যান", "courier, parcel"),
            occupation("sewing-operator", "Sewing machine operator", "সেলাই মেশিন অপারেটর", "garments, garment operator, silai"),
            occupation("garment-helper", "Garment helper", "গার্মেন্টস হেলপার", "garments helper, helper"),
            occupation("quality-inspector", "Quality inspector", "কোয়ালিটি ইন্সপেক্টর", "qc, quality"),
            occupation("machine-operator", "Machine operator", "মেশিন অপারেটর", "factory machine, operator"),
            occupation("factory-worker", "Factory worker", "কারখানা শ্রমিক", "factory, karkhana, sromik"),
            occupation("security-guard", "Security guard", "সিকিউরিটি গার্ড", "guard, darowan, দারোয়ান, nirapotta"),
            occupation("electrician", "Electrician", "ইলেকট্রিশিয়ান", "electric mistri, bijli, electric"),
            occupation("plumber", "Plumber", "প্লাম্বার", "pipe mistri, plumbing"),
            occupation("mason", "Mason", "রাজমিস্ত্রি", "raj mistri, rajmistri"),
            occupation("carpenter", "Carpenter", "কাঠমিস্ত্রি", "kath mistri, kathmistri"),
            occupation("painter", "Painter", "রংমিস্ত্রি", "rong mistri, paint"),
            occupation("welder", "Welder", "ওয়েল্ডার", "welding, jhalai, ঝালাই"),
            occupation("motor-mechanic", "Motor mechanic", "মোটর মেকানিক", "mechanic, garage, gari mistri"),
            occupation("ac-technician", "AC / fridge technician", "এসি / ফ্রিজ টেকনিশিয়ান", "ac, fridge, refrigerator"),
            occupation("construction-worker", "Construction worker", "নির্মাণ শ্রমিক", "jogali, যোগালি, construction"),
            occupation("cook", "Cook", "বাবুর্চি", "baburchi, randhuni, রাঁধুনি, chef"),
            occupation("kitchen-helper", "Kitchen helper", "কিচেন হেলপার", "kitchen, rannaghor"),
            occupation("waiter", "Waiter", "ওয়েটার", "restaurant, hotel boy"),
            occupation("domestic-worker", "Domestic worker", "গৃহকর্মী", "kajer bua, bua, housemaid, maid"),
            occupation("cleaner", "Cleaner", "পরিচ্ছন্নতাকর্মী", "cleaning, jharudar"),
            occupation("caregiver", "Caregiver", "কেয়ারগিভার", "patient care, ayah, আয়া, nurse aid"),
            occupation("salesperson", "Shop salesperson", "দোকানের বিক্রয়কর্মী", "salesman, dokan, sales"),
            occupation("cashier", "Cashier", "ক্যাশিয়ার", "cash, billing"),
            occupation("warehouse-helper", "Warehouse helper", "গুদাম সহকারী", "godown, warehouse"),
            occupation("loader", "Loader", "লোডার", "kuli, কুলি, porter"),
            occupation("office-assistant", "Office assistant", "অফিস সহকারী", "office boy, peon, পিয়ন"),
            occupation("receptionist", "Receptionist", "রিসেপশনিস্ট", "front desk, reception"),
            occupation("gardener", "Gardener", "মালি", "mali, garden"),
            occupation("tailor", "Tailor", "দর্জি", "dorji, tailoring"),
            occupation("beautician", "Beautician", "বিউটিশিয়ান", "parlour, parlor, salon"),
            occupation("farm-worker", "Farm worker", "কৃষি শ্রমিক", "krishi, chash, farm"));

    private static Skill skill(String code, String en, String bn, String... occupations) {
        return new Skill(code, en, bn, List.of(occupations));
    }

    private static final List<Skill> SKILLS = List.of(
            skill("heavy-vehicle", "Heavy vehicle driving", "ভারী যান চালানো", "driver", "pickup-driver", "bus-driver"),
            skill("light-vehicle", "Light vehicle driving", "হালকা যান চালানো", "driver", "car-driver", "pickup-driver"),
            skill("route-dhaka", "Route knowledge – Dhaka", "রুট জ্ঞান – ঢাকা",
                    "driver", "car-driver", "pickup-driver", "bus-driver", "delivery-rider", "delivery-man"),
            skill("vehicle-maintenance", "Vehicle maintenance", "গাড়ি রক্ষণাবেক্ষণ",
                    "driver", "car-driver", "pickup-driver", "bus-driver", "motor-mechanic"),
            skill("motorcycle-riding", "Motorcycle riding", "মোটরসাইকেল চালানো", "delivery-rider", "delivery-man"),
            skill("smartphone-maps", "Using maps on a phone", "ফোনে ম্যাপ ব্যবহার",
                    "delivery-rider", "delivery-man", "driver", "car-driver"),
            skill("single-needle", "Single needle machine", "সিঙ্গেল নিডেল মেশিন", "sewing-operator"),
            skill("overlock", "Overlock machine", "ওভারলক মেশিন", "sewing-operator"),
            skill("flatlock", "Flatlock machine", "ফ্ল্যাটলক মেশিন", "sewing-operator"),
            skill("thread-cutting", "Thread cutting and folding", "সুতা কাটা ও ভাঁজ করা", "garment-helper"),
            skill("measurement-check", "Measurement checking", "মাপ যাচাই", "quality-inspector", "garment-helper"),
            skill("machine-setup", "Machine setup", "মেশিন সেটআপ", "machine-operator", "factory-worker"),
            skill("packing", "Packing", "প্যাকিং", "factory-worker", "warehouse-helper", "garment-helper"),
            skill("cctv-monitoring", "CCTV monitoring", "সিসিটিভি পর্যবেক্ষণ", "security-guard"),
            skill("gate-control", "Gate and visitor control", "গেট ও দর্শনার্থী নিয়ন্ত্রণ", "security-guard", "receptionist"),
            skill("house-wiring", "House wiring", "বাসাবাড়ির ওয়্যারিং", "electrician"),
            skill("industrial-wiring", "Industrial wiring", "কারখানার ওয়্যারিং", "electrician"),
            skill("pipe-fitting", "Pipe fitting", "পাইপ ফিটিং", "plumber"),
            skill("sanitary-fitting", "Sanitary fitting", "স্যানিটারি ফিটিং", "plumber"),
            skill("brick-work", "Brick work", "ইটের গাঁথুনি", "mason", "construction-worker"),
            skill("plastering", "Plastering", "প্লাস্টার", "mason", "construction-worker"),
            skill("tiles", "Tiles fitting", "টাইলস বসানো", "mason"),
            skill("furniture-making", "Furniture making", "আসবাব তৈরি", "carpenter"),
            skill("door-window", "Door and window fitting", "দরজা-জানালা লাগানো", "carpenter"),
            skill("wall-painting", "Wall painting", "দেয়াল রং করা", "painter"),
            skill("arc-welding", "Arc welding", "আর্ক ওয়েল্ডিং", "welder"),
            skill("gas-welding", "Gas welding", "গ্যাস ওয়েল্ডিং", "welder"),
            skill("engine-repair", "Engine repair", "ইঞ্জিন মেরামত", "motor-mechanic"),
            skill("ac-servicing", "AC servicing", "এসি সার্ভিসিং", "ac-technician"),
            skill("fridge-repair", "Fridge repair", "ফ্রিজ মেরামত", "ac-technician"),
            skill("bangla-cooking", "Bangladeshi cooking", "দেশি রান্না", "cook", "domestic-worker", "kitchen-helper"),
            skill("chinese-cooking", "Chinese and fast food", "চাইনিজ ও ফাস্ট ফুড", "cook"),
            skill("food-hygiene", "Food hygiene", "খাবারের পরিচ্ছন্নতা", "cook", "kitchen-helper", "waiter"),
            skill("customer-service", "Customer service", "গ্রাহক সেবা", "waiter", "salesperson", "cashier", "receptionist"),
            skill("house-cleaning", "House cleaning", "ঘর পরিষ্কার", "domestic-worker", "cleaner"),
            skill("child-care", "Child care", "শিশু দেখাশোনা", "domestic-worker", "caregiver"),
            skill("elderly-care", "Elderly care", "বয়স্কদের সেবা", "caregiver", "domestic-worker"),
            skill("cash-handling", "Cash handling", "টাকা লেনদেন", "cashier", "salesperson"),
            skill("pos-billing", "POS billing", "পিওএস বিলিং", "cashier", "salesperson"),
            skill("stock-keeping", "Stock keeping", "মালামালের হিসাব রাখা", "warehouse-helper", "salesperson"),
            skill("loading-unloading", "Loading and unloading", "মাল ওঠানো-নামানো", "loader", "warehouse-helper", "delivery-man"),
            skill("forklift", "Forklift operation", "ফর্কলিফট চালানো", "warehouse-helper", "loader", "machine-operator"),
            skill("computer-basic", "Basic computer", "কম্পিউটারের প্রাথমিক জ্ঞান", "office-assistant", "receptionist", "cashier"),
            skill("tea-service", "Tea and office service", "চা ও অফিস সেবা", "office-assistant"),
            skill("gardening", "Gardening", "বাগান পরিচর্যা", "gardener", "farm-worker"),
            skill("cutting-sewing", "Cutting and sewing", "কাটিং ও সেলাই", "tailor"),
            skill("hair-cutting", "Hair cutting", "চুল কাটা", "beautician"),
            skill("makeup", "Makeup", "মেকআপ", "beautician"),
            skill("crop-farming", "Crop farming", "ফসল চাষ", "farm-worker"),
            skill("first-aid", "First aid", "প্রাথমিক চিকিৎসা", "caregiver", "security-guard"));

    private static final Map<String, Occupation> BY_CODE = OCCUPATIONS.stream()
            .map(Entry::occupation)
            .collect(Collectors.toUnmodifiableMap(Occupation::code, Function.identity()));

    @Override
    public List<Occupation> occupations() {
        return OCCUPATIONS.stream().map(Entry::occupation).toList();
    }

    @Override
    public List<Occupation> searchOccupations(String text) {
        String query = normalize(text);
        if (query.isEmpty()) return occupations();
        return OCCUPATIONS.stream().filter(entry -> entry.matches(query)).map(Entry::occupation).toList();
    }

    @Override
    public List<Occupation> matchOccupations(String word) {
        String query = Normalizer.normalize(normalize(word), Normalizer.Form.NFC);
        if (query.length() < 2) return List.of();
        Set<String> trigrams = Trigrams.of(spellingKey(query));
        return OCCUPATIONS.stream().filter(entry -> entry.matchesWord(query, trigrams)).map(Entry::occupation).toList();
    }

    @Override
    public Optional<Occupation> occupation(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(BY_CODE.get(code));
    }

    @Override
    public List<Skill> skills(String occupationCode, String text) {
        String query = normalize(text);
        Stream<Skill> skills = SKILLS.stream();
        if (occupationCode != null && !occupationCode.isBlank()) {
            skills = skills.filter(skill -> skill.occupations().contains(occupationCode.strip()));
        }
        if (!query.isEmpty()) {
            skills = skills.filter(skill -> contains(skill.en(), query) || contains(skill.bn(), query));
        }
        return skills.toList();
    }

    /** The codes must stay unique and every skill must point at a real occupation (checked by a test). */
    static List<String> problems() {
        List<String> codes = OCCUPATIONS.stream().map(entry -> entry.occupation().code()).toList();
        Stream<String> duplicates = codes.stream().filter(code -> codes.indexOf(code) != codes.lastIndexOf(code));
        Stream<String> unknown = SKILLS.stream()
                .flatMap(skill -> skill.occupations().stream().filter(code -> !BY_CODE.containsKey(code))
                        .map(code -> skill.code() + " → " + code));
        return Stream.concat(duplicates.distinct(), unknown).toList();
    }

    private static String normalize(String text) {
        return text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
    }

    /** The words of a text in lower case (NFC), split at spaces and punctuation; joiners stay inside Bangla words. */
    static List<String> words(String text) {
        String normalized = Normalizer.normalize(normalize(text), Normalizer.Form.NFC);
        return Arrays.stream(NOT_A_WORD.split(normalized)).filter(word -> !word.isEmpty()).toList();
    }

    /**
     * A word as a spelling key in Latin letters, so the different ways of writing one word compare equal: Bangla is
     * transliterated ("প্লাম্বার" → "plambar", "ড্রাইভার" → "draibhar"), then sounds that Banglish writes in several ways
     * are made one: aspirates (bh, kh, th, ...), v/b, z/j, q/k, y/i, ee/i, oo/u and double letters. "draiver" →
     * "draiber", "ড্রাইভার" → "draibar", "security" and "securiti" → "securiti".
     */
    static String spellingKey(String word) {
        String latin = Transliteration.isBangla(word) ? Transliteration.toLatin(word) : word.toLowerCase(Locale.ROOT);
        String s = Normalizer.normalize(latin, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]", "");
        s = s.replace("chh", "ch").replace("kh", "k").replace("gh", "g").replace("jh", "j").replace("th", "t")
                .replace("dh", "d").replace("ph", "f").replace("bh", "b").replace("sh", "s");
        s = s.replace('v', 'b').replace('z', 'j').replace('q', 'k').replace('y', 'i');
        s = s.replace("ee", "i").replace("oo", "u");
        return s.replaceAll("(.)\\1+", "$1");
    }

    private static boolean contains(String haystack, String query) {
        return haystack.toLowerCase(Locale.ROOT).contains(query);
    }
}
