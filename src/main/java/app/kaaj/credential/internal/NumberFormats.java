package app.kaaj.credential.internal;

import java.util.Locale;
import java.util.regex.Pattern;

/** Model: the document number formats, kept in one place. */
final class NumberFormats {
    private NumberFormats() {}

    /** Private training certificates: 4 to 30 letters and digits, groups joined by / or -. */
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

    static boolean valid(String normalized) {
        if (normalized == null) return false;
        return CERTIFICATE.matcher(normalized).matches();
    }

    /** Letters and digits only, for finding one document on two accounts. */
    static String key(String normalized) {
        if (normalized == null) return null;
        String key = normalized.replaceAll("[^A-Z0-9]", "");
        return key.isEmpty() ? null : key;
    }
}
