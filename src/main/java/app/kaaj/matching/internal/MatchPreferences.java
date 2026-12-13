package app.kaaj.matching.internal;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Model (data access): how far each job seeker will travel to work ({@code match_preference}, V310). Without a row,
 * {@code kaaj.matching.default-radius-km}.
 */
@Component
class MatchPreferences {
    private final JdbcClient jdbc;
    private final MatchSettings settings;

    MatchPreferences(JdbcClient jdbc, MatchSettings settings) {
        this.jdbc = jdbc;
        this.settings = settings;
    }

    int radiusOf(UUID userId) {
        return jdbc.sql("SELECT travel_radius_km FROM match_preference WHERE user_id = :id").param("id", userId)
                .query(Integer.class).optional().orElse(settings.defaultRadiusKm());
    }

    /** Every one of them, the default included. */
    Map<UUID, Integer> radiiOf(Collection<UUID> userIds) {
        Map<UUID, Integer> radii = new HashMap<>();
        for (UUID id : userIds) radii.put(id, settings.defaultRadiusKm());
        if (userIds.isEmpty()) return radii;
        jdbc.sql("SELECT user_id, travel_radius_km FROM match_preference WHERE user_id IN (:ids)").param("ids", userIds)
                .query((rs, row) -> radii.put(rs.getObject("user_id", UUID.class), rs.getInt("travel_radius_km")))
                .list();
        return radii;
    }

    void setRadius(UUID userId, int km) {
        jdbc.sql("""
                INSERT INTO match_preference (user_id, travel_radius_km, updated_at) VALUES (:id, :km, now())
                ON CONFLICT (user_id) DO UPDATE SET travel_radius_km = EXCLUDED.travel_radius_km, updated_at = now()""")
                .param("id", userId).param("km", km).update();
    }
}
