package app.kaaj.matching.internal;

import java.text.Normalizer;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import app.kaaj.shared.Taxonomy;
import org.springframework.stereotype.Component;

/**
 * Model: what matching takes from the shared {@link Taxonomy}. Skills are free text on profiles and posts ("Light
 * vehicle driving", "হালকা যান চালানো", "light vehicle driving"), so each is compared by a {@link #key}: its taxonomy code
 * when it names a taxonomy skill in English or Bangla, otherwise its own text in lower case. Two occupations are related
 * when a taxonomy skill goes with both (car driver and pickup driver share light vehicle driving).
 */
@Component
class TaxonomyTerms {
    private final Taxonomy taxonomy;
    private final Map<String, Taxonomy.Skill> skillsByName = new HashMap<>();
    private final Map<String, Set<String>> related = new HashMap<>();

    TaxonomyTerms(Taxonomy taxonomy) {
        this.taxonomy = taxonomy;
        for (Taxonomy.Skill skill : taxonomy.skills(null, null)) {
            for (String name : new String[] {skill.code(), skill.en(), skill.bn()}) {
                if (name != null && !name.isBlank()) skillsByName.putIfAbsent(plain(name), skill);
            }
            for (String occupation : skill.occupations()) {
                related.computeIfAbsent(occupation, code -> new HashSet<>()).addAll(skill.occupations());
            }
        }
    }

    /** The same key for the same skill, however it was written. */
    String key(String skill) {
        String plain = plain(skill);
        Taxonomy.Skill known = skillsByName.get(plain);
        return known == null ? plain : known.code();
    }

    /** The taxonomy skill the text names, in English or Bangla. */
    Optional<Taxonomy.Skill> skill(String text) {
        return Optional.ofNullable(skillsByName.get(plain(text)));
    }

    /** "Light vehicle driving / হালকা যান চালানো" for a taxonomy skill; the text itself otherwise. */
    String skillNames(String text) {
        return skill(text).map(s -> s.en() + " / " + s.bn()).orElse(text.strip());
    }

    /** "Pickup / truck driver / পিকআপ / ট্রাক ড্রাইভার"; the code itself for a code the taxonomy doesn't know. */
    String occupationNames(String code) {
        return taxonomy.occupation(code).map(o -> o.en() + " / " + o.bn()).orElse(code);
    }

    /**
     * How well a person's occupations fit a post's: 1 for the same occupation, 0.5 for a related one, 0 otherwise.
     */
    double occupationFit(Collection<String> personOccupations, String jobOccupation) {
        if (jobOccupation == null || personOccupations.isEmpty()) return 0;
        if (personOccupations.contains(jobOccupation)) return 1;
        Set<String> near = related.getOrDefault(jobOccupation, Set.of());
        for (String occupation : personOccupations) {
            if (near.contains(occupation)) return 0.5;
        }
        return 0;
    }

    /** Lower case, NFC, single spaces: how two spellings of one name are compared. */
    static String plain(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFC).strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
