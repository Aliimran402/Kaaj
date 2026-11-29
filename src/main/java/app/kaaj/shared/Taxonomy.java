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

    Optional<Occupation> occupation(String code);

    /** Skills, optionally only those that go with one occupation and/or whose names contain the text. */
    List<Skill> skills(String occupationCode, String text);

    /** An occupation such as "driver" / "ড্রাইভার". */
    record Occupation(String code, String en, String bn) {}

    /** A suggested skill and the occupations it usually goes with. */
    record Skill(String code, String en, String bn, List<String> occupations) {}
}
