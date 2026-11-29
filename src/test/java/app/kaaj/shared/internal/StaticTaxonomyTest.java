package app.kaaj.shared.internal;

import static org.assertj.core.api.Assertions.assertThat;

import app.kaaj.shared.Taxonomy.Occupation;
import app.kaaj.shared.Taxonomy.Skill;
import org.junit.jupiter.api.Test;

class StaticTaxonomyTest {
    final StaticTaxonomy taxonomy = new StaticTaxonomy();

    @Test
    void codesAreUniqueAndEverySkillBelongsToARealOccupation() {
        assertThat(StaticTaxonomy.problems()).isEmpty();
        assertThat(taxonomy.occupations()).hasSizeGreaterThan(30);
        assertThat(taxonomy.occupations()).allSatisfy(o -> assertThat(o.code()).matches("[a-z]+(-[a-z]+)*"));
    }

    @Test
    void findsOccupationsInBanglaBanglishAndEnglish() {
        assertThat(taxonomy.searchOccupations("ড্রাইভার")).extracting(Occupation::code).contains("driver", "bus-driver");
        assertThat(taxonomy.searchOccupations("raj mistri")).extracting(Occupation::code).containsExactly("mason");
        assertThat(taxonomy.searchOccupations("  ELECTRIC ")).extracting(Occupation::code).containsExactly("electrician");
        assertThat(taxonomy.searchOccupations("")).hasSameSizeAs(taxonomy.occupations());
        assertThat(taxonomy.searchOccupations("astronaut")).isEmpty();
    }

    @Test
    void looksUpOneOccupationByCode() {
        assertThat(taxonomy.occupation("driver")).get().extracting(Occupation::bn).isEqualTo("ড্রাইভার");
        assertThat(taxonomy.occupation("Driver")).isEmpty();
        assertThat(taxonomy.occupation(null)).isEmpty();
    }

    @Test
    void suggestsSkillsForAnOccupation() {
        assertThat(taxonomy.skills("driver", null)).extracting(Skill::en)
                .contains("Heavy vehicle driving", "Route knowledge – Dhaka", "Vehicle maintenance")
                .doesNotContain("Overlock machine");
        assertThat(taxonomy.skills(null, "ওয়েল্ডিং")).extracting(Skill::code).containsExactly("arc-welding", "gas-welding");
        assertThat(taxonomy.skills("", "")).hasSizeGreaterThan(40);
    }
}
