package app.kaaj.matching;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A post that just went live suits these job seekers well (M3-1): each scored at least
 * {@code kaaj.matching.new-match-threshold}, is within their travel radius and holds the documents it asks for. A job
 * seeker is in at most one such event per post and in at most {@code kaaj.matching.new-matches-per-day} a day.
 * Published after the commit of the {@code match_notice} rows; notifications (M3-3) will tell them.
 *
 * @param seekerUserIds the job seekers' user accounts, the best match first
 */
public record NewMatchesFound(UUID jobId, List<UUID> seekerUserIds, Instant at) {}
