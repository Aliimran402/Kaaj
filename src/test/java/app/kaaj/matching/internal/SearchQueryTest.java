package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.Cursor;
import org.junit.jupiter.api.Test;

/** The SQL itself runs against PostgreSQL in JobSearchFlowTests; these check how it is put together. */
class SearchQueryTest {
    static final Instant NOW = Instant.parse("2026-12-06T06:00:00Z");
    static final Origin MIRPUR = Origin.map(23.8069, 90.3687);
    final UUID id = UUID.randomUUID();

    @Test
    void withoutFiltersEveryLivePostNewestFirst() {
        SearchQuery.Sql sql = SearchQuery.page(SearchFilters.none(), SearchSort.NEWEST, null, NOW, 0.5, 21);
        assertThat(sql.text())
                .contains("WHERE j.status = 'PUBLISHED' AND j.expires_at > :now")
                .contains("ORDER BY j.published_at DESC, j.id DESC")
                .endsWith("LIMIT :limit")
                .doesNotContain("origin", "ILIKE", "ST_");
        assertThat(sql.params()).containsOnly(Map.entry("now", NOW.atOffset(ZoneOffset.UTC)), Map.entry("limit", 21));
    }

    @Test
    void whatPeopleTypeIsBoundNeverWrittenIntoTheSql() {
        String typed = "50%_off'; drop table job; --";
        SearchFilters filters = new SearchFilters(new Keywords(List.of(new Keywords.Word(typed, List.of()))),
                null, null, null, null, null, null);
        SearchQuery.Sql sql = SearchQuery.page(filters, SearchSort.NEWEST, null, NOW, 0.5, 21);
        assertThat(sql.text()).doesNotContain("50%", "drop table", "--");
        assertThat(sql.params())
                .containsEntry("like0", "%50\\%\\_off'; drop table job; --%")   // % and _ mean only themselves
                .containsEntry("word0", typed);
    }

    @Test
    void aWordMatchesTitlesAreaOccupationAndNearSpellings() {
        Keywords keywords = new Keywords(List.of(
                new Keywords.Word("draiver", List.of("driver", "bus-driver")),
                new Keywords.Word("car", List.of())));
        SearchQuery.Sql sql = SearchQuery.page(new SearchFilters(keywords, null, null, null, null, null, null),
                SearchSort.NEWEST, null, NOW, 0.5, 21);
        assertThat(sql.text())
                .contains("normalize(j.title_bn, NFC) AS title_bn", "normalize(COALESCE(j.area_name, ''), NFC) AS area")
                .contains("t.title_bn ILIKE :like0", "t.title_en ILIKE :like0", "t.area ILIKE :like0")
                .contains("word_similarity(:word0, t.title_bn) >= :similarity")
                .contains("word_similarity(:word0, t.title_en) >= :similarity")
                .contains("j.occupation_code IN (:occupations0)")
                .contains("t.title_bn ILIKE :like1")
                // a short word only as it is written, and it points at no occupation
                .doesNotContain(":word1", ":occupations1");
        assertThat(sql.params()).containsEntry("like0", "%draiver%").containsEntry("similarity", 0.5)
                .containsEntry("occupations0", List.of("driver", "bus-driver")).containsEntry("like1", "%car%");
    }

    @Test
    void eachFilterAddsItsCondition() {
        SearchFilters filters = new SearchFilters(Keywords.NONE, "driver", MIRPUR, 5, 18_200, JobType.FULL_TIME,
                WorkShift.NIGHT);
        SearchQuery.Sql sql = SearchQuery.page(filters, SearchSort.NEAREST, null, NOW, 0.5, 21);
        assertThat(sql.text())
                .startsWith("WITH origin AS (SELECT CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography) AS point)")
                .contains("j.occupation_code = :occupation")
                .contains("(j.remote OR ST_DWithin(j.location, o.point, :radius))")
                .contains("ELSE ST_Distance(j.location, o.point) END AS metres")
                .contains("j.wage_monthly_max >= :wage")
                .contains("j.job_type = :jobType")
                .contains("j.shift IN (:shift, 'FLEXIBLE')")
                .contains("ORDER BY COALESCE(d.metres, CAST('Infinity' AS double precision)), j.id");
        assertThat(sql.params()).containsEntry("occupation", "driver").containsEntry("radius", 5_000.0)
                .containsEntry("wage", 18_200).containsEntry("jobType", "FULL_TIME").containsEntry("shift", "NIGHT")
                .containsEntry("lat", 23.8069).containsEntry("lng", 90.3687);
    }

    @Test
    void theFlexibleShiftFilterTakesOnlyFlexiblePosts() {
        SearchFilters filters = new SearchFilters(Keywords.NONE, null, null, null, null, null, WorkShift.FLEXIBLE);
        SearchQuery.Sql sql = SearchQuery.page(filters, SearchSort.NEWEST, null, NOW, 0.5, 21);
        assertThat(sql.text()).contains("j.shift = 'FLEXIBLE'").doesNotContain(":shift");
    }

    @Test
    void theNextPageStartsAfterTheLastResultInEachSort() {
        Instant at = Instant.parse("2026-12-05T10:00:00.123456Z");
        SearchQuery.Sql newest = SearchQuery.page(SearchFilters.none(), SearchSort.NEWEST,
                SearchCursor.newest(at, id), NOW, 0.5, 21);
        assertThat(newest.text()).contains("(j.published_at, j.id) < (:after, :afterId)");
        assertThat(newest.params()).containsEntry("after", at.atOffset(ZoneOffset.UTC)).containsEntry("afterId", id);

        SearchQuery.Sql wage = SearchQuery.page(SearchFilters.none(), SearchSort.WAGE, SearchCursor.wage(26_000, id),
                NOW, 0.5, 21);
        assertThat(wage.text())
                .contains("(COALESCE(j.wage_monthly_max, 0), j.id) < (:after, :afterId)")
                .contains("ORDER BY COALESCE(j.wage_monthly_max, 0) DESC, j.id DESC");
        assertThat(wage.params()).containsEntry("after", 26_000);

        SearchFilters located = new SearchFilters(Keywords.NONE, null, MIRPUR, null, null, null, null);
        SearchQuery.Sql nearest = SearchQuery.page(located, SearchSort.NEAREST,
                SearchCursor.nearest(Double.POSITIVE_INFINITY, id), NOW, 0.5, 21);
        assertThat(nearest.text())
                .contains("(COALESCE(d.metres, CAST('Infinity' AS double precision)), j.id) > (:after, :afterId)");
        assertThat(nearest.params()).containsEntry("after", Double.POSITIVE_INFINITY);
    }

    @Test
    void sortingOrLimitingByDistanceNeedsAPoint() {
        assertThatThrownBy(() -> SearchQuery.page(SearchFilters.none(), SearchSort.NEAREST, null, NOW, 0.5, 21))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SearchFilters(Keywords.NONE, null, null, 5, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SearchQuery.page(SearchFilters.none(), SearchSort.NEWEST,
                SearchCursor.wage(100, id), NOW, 0.5, 21)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theCountAppliesTheSameFilters() {
        Keywords keywords = new Keywords(List.of(new Keywords.Word("driver", List.of("driver"))));
        SearchFilters filters = new SearchFilters(keywords, null, MIRPUR, 15, 26_000, null, WorkShift.DAY);
        SearchQuery.Sql page = SearchQuery.page(filters, SearchSort.NEWEST, null, NOW, 0.5, 21);
        SearchQuery.Sql count = SearchQuery.count(filters, NOW, 0.5);
        assertThat(count.text()).startsWith("WITH origin AS").contains("SELECT count(*)").doesNotContain("LIMIT");
        assertThat(page.text()).contains(count.text().substring(count.text().indexOf("WHERE")));
        assertThat(page.params()).containsAllEntriesOf(count.params());
    }

    @Test
    void savedJobsTheMostRecentlySavedFirst() {
        UUID user = UUID.randomUUID();
        SearchQuery.Sql first = SearchQuery.saved(user, null, NOW, 21);
        assertThat(first.text())
                .contains("FROM saved_job s", "WHERE s.user_id = :user", "ORDER BY s.saved_at DESC, s.job_id DESC")
                .contains("THEN 'OPEN'", "THEN 'PAUSED'", "ELSE 'CLOSED'")
                .doesNotContain(":afterAt");
        Instant at = Instant.parse("2026-12-05T10:00:00Z");
        SearchQuery.Sql next = SearchQuery.saved(user, new Cursor(at, id), NOW, 21);
        assertThat(next.text()).contains("(s.saved_at, s.job_id) < (:afterAt, :afterId)");
        assertThat(next.params()).containsEntry("user", user).containsEntry("afterId", id)
                .containsEntry("afterAt", at.atOffset(ZoneOffset.UTC));
    }
}
