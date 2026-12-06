package app.kaaj.shared;

import java.util.List;
import java.util.Optional;

/**
 * The occupations and skills Kaaj knows, in Bangla and English, searchable in Bangla, Banglish and English.
 * Job seeker profiles (M1-2) store occupation codes from here, so search (M2-1) and matching (M3-1) compare codes, not
 * free text in two languages. Also served to the web app at {@code GET /api/v1/taxonomy/occupations} and
 * {@code GET /api/v1/taxonomy/skills}.
 */
public interface Taxonomy {

    /** Every occupation, in the order the web app lists them. */
    List<Occupation> occupations();

    /** Occupations whose English or Bangla name or a Banglish alias contains the text; all of them for a blank text. */
    List<Occupation> searchOccupations(String text);

    /**
     * The occupations one search word points at, tolerating spelling: a word of an English or Bangla name or of a
     * Banglish alias that starts with it ("driv", "ড্রাইভ"), that it starts with ("drivers", "ড্রাইভারের"), or that is
     * spelled nearly the same ("draiver", "plambar"; Bangla names are compared in Latin letters too). Job search (M2-1)
     * uses it so that "draiver", "ড্রাইভার" and "driver" all find driver posts. Nothing for a blank or one-letter word.
     * The default, for small test taxonomies, only finds names and aliases that contain the word.
     */
    default List<Occupation> matchOccupations(String word) {
        String query = word == null ? "" : word.strip();
        return query.codePointCount(0, query.length()) < 2 ? List.of() : searchOccupations(query);
    }

    Optional<Occupation> occupation(String code);

    /** Skills, optionally only those that go with one occupation and/or whose names contain the text. */
    List<Skill> skills(String occupationCode, String text);

    /** An occupation such as "driver" / "ড্রাইভার". */
    record Occupation(String code, String en, String bn) {}

    /** A suggested skill and the occupations it usually goes with. */
    record Skill(String code, String en, String bn, List<String> occupations) {}
}
