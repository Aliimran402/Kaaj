package app.kaaj.credential.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import app.kaaj.credential.internal.CredentialReading.Confidence;
import app.kaaj.credential.internal.CredentialReading.Kind;
import app.kaaj.credential.internal.CredentialReading.LicenceType;
import app.kaaj.shared.Taxonomy;

/**
 * Made-up documents for the tests: Rahim's professional light-vehicle licence (the persona in the context file) and a
 * vocational certificate. Never a real person's document. Public for the flow tests in {@code app.kaaj}.
 */
public final class Samples {
    private Samples() {}

    public static final String RAHIM = "Md. Rahim Mia";
    public static final String LICENCE_NUMBER = "DK0123456L00001";
    public static final Confidence SURE = new Confidence(0.97, 0.95, 0.93, 0.9, 0.94);

    /** Rahim's professional light-vehicle licence, read clearly, valid for two more years. */
    public static CredentialReading licence(LocalDate today) {
        return licence("MD. RAHIM MIA", LICENCE_NUMBER, "Light", LicenceType.PROFESSIONAL,
                today.plusYears(2).toString(), SURE);
    }

    public static CredentialReading licence(String name, String number, String category, LicenceType type,
                                            String expiry, Confidence confidence) {
        return new CredentialReading(Kind.DRIVING_LICENCE, name, name, number, category, type, "2021-06-01", expiry,
                confidence, List.of());
    }

    /** A vocational certificate for a trade; certificates have no expiry date. */
    public static CredentialReading certificate(String name, String number, String trade) {
        return new CredentialReading(Kind.VOCATIONAL_CERT, name, name, number, trade, LicenceType.NOT_SHOWN,
                "2023-03-15", "", SURE, List.of("expiryDate"));
    }

    /** A few occupations of the real taxonomy (StaticTaxonomy), with the same codes. */
    public static Taxonomy taxonomy() {
        List<Taxonomy.Occupation> occupations = List.of(
                new Taxonomy.Occupation("driver", "Driver", "ড্রাইভার"),
                new Taxonomy.Occupation("bus-driver", "Bus driver", "বাস ড্রাইভার"),
                new Taxonomy.Occupation("electrician", "Electrician", "ইলেকট্রিশিয়ান"),
                new Taxonomy.Occupation("welder", "Welder", "ওয়েল্ডার"),
                new Taxonomy.Occupation("cook", "Cook", "বাবুর্চি"),
                new Taxonomy.Occupation("ac-technician", "AC / fridge technician", "এসি / ফ্রিজ টেকনিশিয়ান"),
                new Taxonomy.Occupation("motor-mechanic", "Motor mechanic", "মোটর মেকানিক"),
                new Taxonomy.Occupation("sewing-operator", "Sewing machine operator", "সেলাই মেশিন অপারেটর"),
                new Taxonomy.Occupation("machine-operator", "Machine operator", "মেশিন অপারেটর"),
                new Taxonomy.Occupation("plumber", "Plumber", "প্লাম্বার"));
        return new Taxonomy() {
            @Override public List<Occupation> occupations() { return occupations; }

            @Override public List<Occupation> searchOccupations(String text) {
                String query = text == null ? "" : text.toLowerCase(Locale.ROOT);
                return occupations.stream().filter(o -> o.en().toLowerCase(Locale.ROOT).contains(query)).toList();
            }

            @Override public Optional<Occupation> occupation(String code) {
                return occupations.stream().filter(o -> o.code().equals(code)).findFirst();
            }

            @Override public List<Skill> skills(String occupationCode, String text) { return List.of(); }
        };
    }
}
