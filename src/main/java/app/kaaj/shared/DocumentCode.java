package app.kaaj.shared;

import java.util.Collection;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What a verified document proves, as one short code that skill certification (M1-1), job requirements and matching
 * share using a CERT: prefix and an occupation code from the taxonomy.
 */
public record DocumentCode(String value) {

    private static final String CERT = "CERT:";
    private static final Pattern FORMAT = Pattern.compile(
            "^CERT:[a-z0-9]+(-[a-z0-9]+)*$");

    public DocumentCode {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Not a document code: " + value);
        }
    }

    /** A certificate for a trade, by its occupation code in the taxonomy ("welder"). */
    public static DocumentCode certificate(String occupationCode) {
        return new DocumentCode(CERT + occupationCode);
    }

    /** The code, or empty when the text isn't a document code. */
    public static Optional<DocumentCode> parse(String value) {
        return value != null && FORMAT.matcher(value).matches() ? Optional.of(new DocumentCode(value)) : Optional.empty();
    }

    /** The occupation code of a certificate. */
    public String trade() {
        return value.substring(CERT.length());
    }

    /** Whether any of these held codes meets the requirement. */
    public static boolean anySatisfies(Collection<DocumentCode> held, DocumentCode required) {
        return held.contains(required);
    }

    @Override
    public String toString() { return value; }
}
