package app.kaaj.credential.internal;

import java.util.Locale;
import java.util.regex.Pattern;

import app.kaaj.credential.DocumentType;

/** Model: the document number formats, kept in one place. */
final class NumberFormats {
    private NumberFormats() {}

    /**
     * BRTA smart-card driving licences: two letters for the issuing office, seven digits, a letter and five digits,
     * for example {@code DK0123456L00001}. Taken from sample cards, not from a BRTA specification: check it against a
     * real (sample) licence. A number that doesn't fit goes to an admin; it is never rejected automatically.
     */
    static final Pattern DRIVING_LICENCE = Pattern.compile("^[A-Z]{2}\\d{7}[A-Z]\\d{5}$");

    /** Certificates (BTEB, NSDA, training centres): 4 to 30 letters and digits, groups joined by / or -. */
    static final Pattern CERTIFICATE = Pattern.compile("^(?=.{4,30}$)[A-Z0-9]+([/-][A-Z0-9]+)*$");

    /** "dk-0123 456 l00001" → "DK-0123456L00001": ASCII digits, upper case, no spaces or dots; null when empty. */
    static String normalize(String number) {
        if (number == null) return null;
        StringBuilder out = new StringBuilder(number.length());
        number.codePoints().forEach(c -> {
            if (c >= '০' && c <= '৯') out.append((char) ('0' + (c - '০')));   // Bangla digits
            else if (!Character.isWhitespace(c) && c != '.') out.appendCodePoint(c);
        });
        String result = out.toString().toUpperCase(Locale.ROOT);
        return result.isEmpty() ? null : result;
    }

    static boolean valid(DocumentType type, String normalized) {
        if (normalized == null) return false;
        if (type.isLicence()) return DRIVING_LICENCE.matcher(normalized.replace("-", "").replace("/", "")).matches();
        return CERTIFICATE.matcher(normalized).matches();
    }

    /** Letters and digits only, for finding one document on two accounts. */
    static String key(String normalized) {
        if (normalized == null) return null;
        String key = normalized.replaceAll("[^A-Z0-9]", "");
        return key.isEmpty() ? null : key;
    }
}
