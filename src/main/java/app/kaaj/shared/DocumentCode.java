package app.kaaj.shared;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What a verified document proves, as one short code that skill certification (M1-1), job requirements and matching
 * share: a driving licence class, for example {@code DRIVING_PRO_LIGHT} (professional, light vehicle) or
 * {@code DRIVING_MOTORCYCLE} (non-professional), or a trade certificate, {@code CERT:<occupation code>} with a code from
 * the {@link Taxonomy}, for example {@code CERT:welder}.
 */
public record DocumentCode(String value) {

    /** The BRTA vehicle classes Kaaj tracks: motorcycle (C), three-wheeler (T), light (L), medium (M), heavy (H). */
    public enum LicenceClass {
        MOTORCYCLE, THREE_WHEELER, LIGHT, MEDIUM, HEAVY;

        /**
         * A driver moves up from light to medium to heavy, so a heavy licence also covers medium and light vehicles,
         * and a medium licence covers light ones. Motorcycles and three-wheelers cover only themselves.
         */
        boolean covers(LicenceClass other) {
            if (this == other) return true;
            return switch (this) {
                case HEAVY -> other == MEDIUM || other == LIGHT;
                case MEDIUM -> other == LIGHT;
                default -> false;
            };
        }
    }

    private static final String LICENCE = "DRIVING_";
    private static final String PRO = "PRO_";
    private static final String CERT = "CERT:";
    private static final Pattern FORMAT = Pattern.compile(
            "^DRIVING_(PRO_)?(MOTORCYCLE|THREE_WHEELER|LIGHT|MEDIUM|HEAVY)$|^CERT:[a-z0-9]+(-[a-z0-9]+)*$");

    public DocumentCode {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Not a document code: " + value);
        }
    }

    public static DocumentCode licence(LicenceClass licenceClass, boolean professional) {
        return new DocumentCode(LICENCE + (professional ? PRO : "") + licenceClass.name());
    }

    /** A certificate for a trade, by its occupation code in the taxonomy ("welder"). */
    public static DocumentCode certificate(String occupationCode) {
        return new DocumentCode(CERT + occupationCode);
    }

    /** The code, or empty when the text isn't a document code. */
    public static Optional<DocumentCode> parse(String value) {
        return value != null && FORMAT.matcher(value).matches() ? Optional.of(new DocumentCode(value)) : Optional.empty();
    }

    /** Every licence code, non-professional and professional, lightest class first. */
    public static List<DocumentCode> licenceCodes() {
        List<DocumentCode> codes = new ArrayList<>();
        for (boolean professional : new boolean[] {false, true}) {
            for (LicenceClass licenceClass : LicenceClass.values()) codes.add(licence(licenceClass, professional));
        }
        return List.copyOf(codes);
    }

    public boolean isLicence() { return value.startsWith(LICENCE); }

    public boolean isCertificate() { return value.startsWith(CERT); }

    /** A professional licence: the holder may drive for pay. */
    public boolean professional() { return value.startsWith(LICENCE + PRO); }

    public Optional<LicenceClass> licenceClass() {
        if (!isLicence()) return Optional.empty();
        String name = value.substring((professional() ? LICENCE + PRO : LICENCE).length());
        return Optional.of(LicenceClass.valueOf(name));
    }

    /** The occupation code of a certificate. */
    public Optional<String> trade() {
        return isCertificate() ? Optional.of(value.substring(CERT.length())) : Optional.empty();
    }

    /**
     * Whether holding this document meets a requirement for {@code required}: the same code; a professional licence
     * also meets a non-professional requirement; a heavy licence meets medium and light, and a medium licence meets
     * light (see {@link LicenceClass#covers}). A certificate meets only its own trade.
     */
    public boolean satisfies(DocumentCode required) {
        if (equals(required)) return true;
        if (!isLicence() || !required.isLicence()) return false;
        if (required.professional() && !professional()) return false;
        return licenceClass().orElseThrow().covers(required.licenceClass().orElseThrow());
    }

    /** Whether any of these held codes meets the requirement. */
    public static boolean anySatisfies(Collection<DocumentCode> held, DocumentCode required) {
        return held.stream().anyMatch(code -> code.satisfies(required));
    }

    @Override
    public String toString() { return value; }
}
