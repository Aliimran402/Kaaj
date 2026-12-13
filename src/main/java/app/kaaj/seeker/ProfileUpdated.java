package app.kaaj.seeker;

import java.time.Instant;
import java.util.UUID;

/**
 * A job seeker saved their profile (the first time or after an edit). Matching (M3-1) listens: it embeds the profile
 * again when its text changed, so the "Jobs for you" feed follows the profile.
 */
public record ProfileUpdated(UUID ownerId, Instant at) {}
