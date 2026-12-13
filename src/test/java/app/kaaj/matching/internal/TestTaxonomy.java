package app.kaaj.matching.internal;

import java.util.List;
import java.util.Optional;

import app.kaaj.shared.Taxonomy;

/** Some occupations and skills of the real taxonomy, for plain tests (the app's own one is internal to shared). */
final class TestTaxonomy implements Taxonomy {
    static final TestTaxonomy INSTANCE = new TestTaxonomy();

    private static final List<Occupation> OCCUPATIONS = List.of(
            new Occupation("driver", "Driver", "ড্রাইভার"),
            new Occupation("car-driver", "Private car driver", "প্রাইভেট কার ড্রাইভার"),
            new Occupation("pickup-driver", "Pickup / truck driver", "পিকআপ / ট্রাক ড্রাইভার"),
            new Occupation("cook", "Cook", "বাবুর্চি"),
            new Occupation("sewing-operator", "Sewing machine operator", "সেলাই মেশিন অপারেটর"),
            new Occupation("garment-helper", "Garment helper", "গার্মেন্টস হেলপার"),
            new Occupation("security-guard", "Security guard", "সিকিউরিটি গার্ড"),
            new Occupation("electrician", "Electrician", "ইলেকট্রিশিয়ান"),
            new Occupation("delivery-rider", "Delivery rider", "ডেলিভারি রাইডার"),
            new Occupation("mason", "Mason", "রাজমিস্ত্রি"),
            new Occupation("kitchen-helper", "Kitchen helper", "কিচেন হেলপার"),
            new Occupation("cashier", "Cashier", "ক্যাশিয়ার"),
            new Occupation("loader", "Loader", "লোডার"));

    private static final List<Skill> SKILLS = List.of(
            new Skill("heavy-vehicle", "Heavy vehicle driving", "ভারী যান চালানো", List.of("driver", "pickup-driver")),
            new Skill("light-vehicle", "Light vehicle driving", "হালকা যান চালানো",
                    List.of("driver", "car-driver", "pickup-driver")),
            new Skill("route-dhaka", "Route knowledge – Dhaka", "রুট জ্ঞান – ঢাকা",
                    List.of("driver", "car-driver", "pickup-driver")),
            new Skill("bangla-cooking", "Bangladeshi cooking", "দেশি রান্না", List.of("cook")),
            new Skill("overlock", "Overlock machine", "ওভারলক মেশিন", List.of("sewing-operator")),
            new Skill("single-needle", "Single needle machine", "সিঙ্গেল নিডেল মেশিন", List.of("sewing-operator")),
            new Skill("thread-cutting", "Thread cutting and folding", "সুতা কাটা ও ভাঁজ করা", List.of("garment-helper")),
            new Skill("cctv-monitoring", "CCTV monitoring", "সিসিটিভি পর্যবেক্ষণ", List.of("security-guard")),
            new Skill("house-wiring", "House wiring", "বাসাবাড়ির ওয়্যারিং", List.of("electrician")),
            new Skill("motorcycle-riding", "Motorcycle riding", "মোটরসাইকেল চালানো", List.of("delivery-rider")),
            new Skill("brick-work", "Brick work", "ইটের গাঁথুনি", List.of("mason")),
            new Skill("food-hygiene", "Food hygiene", "খাবারের পরিচ্ছন্নতা", List.of("cook", "kitchen-helper")),
            new Skill("cash-handling", "Cash handling", "টাকা লেনদেন", List.of("cashier")),
            new Skill("loading-unloading", "Loading and unloading", "মাল ওঠানো-নামানো", List.of("loader")));

    static TaxonomyTerms terms() {
        return new TaxonomyTerms(INSTANCE);
    }

    @Override
    public List<Occupation> occupations() {
        return OCCUPATIONS;
    }

    @Override
    public List<Occupation> searchOccupations(String text) {
        return OCCUPATIONS.stream().filter(o -> o.en().toLowerCase().contains(text.toLowerCase())).toList();
    }

    @Override
    public Optional<Occupation> occupation(String code) {
        return OCCUPATIONS.stream().filter(o -> o.code().equals(code)).findFirst();
    }

    @Override
    public List<Skill> skills(String occupationCode, String text) {
        return SKILLS.stream()
                .filter(s -> occupationCode == null || s.occupations().contains(occupationCode))
                .filter(s -> text == null || s.en().toLowerCase().contains(text.toLowerCase()))
                .toList();
    }
}
