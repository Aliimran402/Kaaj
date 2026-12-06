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
    void oneSearchWordFindsItsOccupationsDespiteSpellingAndScript() {
        // M2-1: "draiver", "ড্রাইভার" and "driver" all mean the drivers, with or without an ending
        for (String word : new String[] {"driver", "draiver", "ড্রাইভার", "DRIVERS", "ড্রাইভারের", "driv"}) {
            assertThat(taxonomy.matchOccupations(word)).as(word).extracting(Occupation::code)
                    .containsExactly("driver", "car-driver", "pickup-driver", "bus-driver");
        }
        assertThat(taxonomy.matchOccupations("plambar")).extracting(Occupation::code).containsExactly("plumber");
        assertThat(taxonomy.matchOccupations("প্লাম্বার")).extracting(Occupation::code).containsExactly("plumber");
        assertThat(taxonomy.matchOccupations("electrishan")).extracting(Occupation::code).containsExactly("electrician");
        assertThat(taxonomy.matchOccupations("securiti")).extracting(Occupation::code).containsExactly("security-guard");
        assertThat(taxonomy.matchOccupations("রাজমিস্ত্রি")).extracting(Occupation::code).containsExactly("mason");
    }

    @Test
    void nearbyWordsStayApart() {
        assertThat(taxonomy.matchOccupations("rider")).extracting(Occupation::code).containsExactly("delivery-rider");
        // a short word only as it is written: "car" is no carpenter
        assertThat(taxonomy.matchOccupations("car")).extracting(Occupation::code).containsExactly("car-driver");
        assertThat(taxonomy.matchOccupations("astronaut")).isEmpty();
        assertThat(taxonomy.matchOccupations("x")).isEmpty();
        assertThat(taxonomy.matchOccupations("  ")).isEmpty();
        assertThat(taxonomy.matchOccupations(null)).isEmpty();
    }

    @Test
    void spellingKeysMakeTheWaysOfWritingAWordEqual() {
        assertThat(StaticTaxonomy.spellingKey("draiver")).isEqualTo("draiber");
        assertThat(StaticTaxonomy.spellingKey("ড্রাইভার")).isEqualTo("draibar");
        assertThat(StaticTaxonomy.spellingKey("security")).isEqualTo(StaticTaxonomy.spellingKey("securiti"));
        assertThat(StaticTaxonomy.spellingKey("প্লাম্বার")).isEqualTo("plambar");
        assertThat(Trigrams.similarity("draiber", "driber")).isEqualTo(0.5);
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
