package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class SearchCursorTest {
    final UUID id = UUID.randomUUID();

    @Test
    void eachSortsCursorGoesThereAndBackAgain() {
        Instant at = Instant.parse("2026-12-01T08:30:00.123456Z");
        SearchCursor newest = SearchCursor.newest(at, id);
        assertThat(SearchCursor.decode(newest.encode(), SearchSort.NEWEST)).isEqualTo(newest);
        assertThat(SearchCursor.decode(newest.encode(), SearchSort.NEWEST).publishedAt()).isEqualTo(at);

        double metres = 4291.123456789012;   // read back exactly, or the next page could repeat a post
        assertThat(SearchCursor.decode(SearchCursor.nearest(metres, id).encode(), SearchSort.NEAREST).metres())
                .isEqualTo(metres);
        assertThat(SearchCursor.decode(SearchCursor.nearest(Double.POSITIVE_INFINITY, id).encode(), SearchSort.NEAREST)
                .metres()).isInfinite();   // remote posts, after every post with a distance

        SearchCursor wage = SearchCursor.wage(28_600, id);
        assertThat(SearchCursor.decode(wage.encode(), SearchSort.WAGE).wage()).isEqualTo(28_600);
        assertThat(SearchCursor.decode(wage.encode(), SearchSort.WAGE).id()).isEqualTo(id);
    }

    @Test
    void aCursorOnlyWorksWithItsOwnSort() {
        String newest = SearchCursor.newest(Instant.now(), id).encode();
        assertThatThrownBy(() -> SearchCursor.decode(newest, SearchSort.WAGE)).hasMessage("error.bad-cursor");
        assertThatThrownBy(() -> SearchCursor.decode(newest, SearchSort.NEAREST)).hasMessage("error.bad-cursor");
    }

    @Test
    void anythingElseIsABadCursor() {
        assertThatThrownBy(() -> SearchCursor.decode("not-a-cursor", SearchSort.NEWEST)).hasMessage("error.bad-cursor");
        assertThatThrownBy(() -> SearchCursor.decode(raw("NEAREST|NaN|" + id), SearchSort.NEAREST))
                .hasMessage("error.bad-cursor");
        assertThatThrownBy(() -> SearchCursor.decode(raw("WAGE|lots|" + id), SearchSort.WAGE))
                .hasMessage("error.bad-cursor");
        assertThatThrownBy(() -> SearchCursor.decode(raw("NEWEST|yesterday|" + id), SearchSort.NEWEST))
                .hasMessage("error.bad-cursor");
        assertThatThrownBy(() -> SearchCursor.decode(raw("WAGE|100|not-an-id"), SearchSort.WAGE))
                .hasMessage("error.bad-cursor");
        assertThatThrownBy(() -> SearchCursor.decode(raw("WAGE|100"), SearchSort.WAGE)).hasMessage("error.bad-cursor");
    }

    private static String raw(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}
