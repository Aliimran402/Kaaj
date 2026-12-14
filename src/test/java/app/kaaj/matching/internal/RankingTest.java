package app.kaaj.matching.internal;

import static app.kaaj.matching.internal.Personas.NOW;
import static app.kaaj.matching.internal.Personas.codes;
import static app.kaaj.matching.internal.Personas.facts;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.kaaj.seeker.WorkShift;
import org.junit.jupiter.api.Test;

/** The re-ranking after the score: boosts and the employer cap. Plain Java. */
class RankingTest {
    final MatchSettings settings = MatchSettings.defaults();

    @Test
    void newThingsGetABoostThatFadesOverFourteenDays() {
        assertThat(Ranking.newBoost(NOW, NOW, settings)).isEqualTo(0.05);
        assertThat(Ranking.newBoost(NOW.minus(Duration.ofDays(7)), NOW, settings)).isCloseTo(0.025, within(1e-9));
        assertThat(Ranking.newBoost(NOW.minus(Duration.ofDays(14)), NOW, settings)).isEqualTo(0.0);
        assertThat(Ranking.newBoost(NOW.minus(Duration.ofDays(40)), NOW, settings)).isEqualTo(0.0);
        assertThat(Ranking.newBoost(null, NOW, settings)).isEqualTo(0.0);
    }

    @Test
    void verifiedDocumentsThatMeetThePostGetABoost() {
        MatchFacts.Job pickup = facts(Personas.pickupJob());
        MatchFacts.Seeker rahim = facts(Personas.rahim(), codes("CERT:pickup-driver"));
        assertThat(Ranking.verifiedBoost(rahim, pickup, true, settings)).isEqualTo(0.05);
        assertThat(Ranking.verifiedBoost(facts(Personas.rahim(), List.of()), pickup, false, settings)).isEqualTo(0.0);

        // A post asking for nothing: a certificate of its own trade still counts
        MatchFacts.Job cook = facts(Personas.job("cook", "বাবুর্চি", "Cook", List.of(), null, List.of(), null,
                WorkShift.DAY, null, null));
        MatchFacts.Seeker certified = facts(Personas.seeker("Rina", "cook", List.of(), 4, null, java.util.Set.of(),
                null, null), codes("CERT:cook"));
        assertThat(Ranking.verifiedBoost(certified, cook, true, settings)).isEqualTo(0.05);
        assertThat(Ranking.verifiedBoost(rahim, cook, true, settings)).isEqualTo(0.0);
    }

    @Test
    void oneEmployerHasAtMostThreeOfTheTopTen() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
        record Post(String name, UUID employer) {}
        List<Post> sorted = new ArrayList<>();
        for (int i = 1; i <= 6; i++) sorted.add(new Post("a" + i, a));    // the six best are all from A
        for (int i = 1; i <= 2; i++) sorted.add(new Post("b" + i, b));
        for (int i = 1; i <= 2; i++) sorted.add(new Post("c" + i, c));
        for (int i = 1; i <= 4; i++) sorted.add(new Post("d" + i, d));

        List<Post> ranked = Ranking.capPerEmployer(sorted, Post::employer, 3, 10);

        assertThat(ranked).hasSameSizeAs(sorted);
        assertThat(ranked.subList(0, 10)).extracting(Post::name)
                .containsExactly("a1", "a2", "a3", "b1", "b2", "c1", "c2", "d1", "d2", "d3");
        // The ones held back come right after the top ten, still in order
        assertThat(ranked.subList(10, 14)).extracting(Post::name).containsExactly("a4", "a5", "a6", "d4");

        // When too few employers are left to fill the top ten, the order simply goes on
        List<Post> onlyA = sorted.subList(0, 6);
        assertThat(Ranking.capPerEmployer(onlyA, Post::employer, 3, 10)).containsExactlyElementsOf(onlyA);
    }

    @Test
    void theScoreShownIsBetweenZeroAndOneWithTwoDecimals() {
        assertThat(Ranking.shown(0.8749)).isEqualTo(0.87);
        assertThat(Ranking.shown(1.04)).isEqualTo(1.0);
        assertThat(Ranking.shown(-0.2)).isEqualTo(0.0);
    }
}
