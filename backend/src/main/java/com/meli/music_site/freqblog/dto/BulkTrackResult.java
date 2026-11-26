package com.meli.music_site.freqblog.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * One entry of {@link BulkLookupResponse#results()}, in the same order as the request items.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record BulkTrackResult(
        // echoed from the request
        String track,
        String artist,
        String isrc,

        boolean found,
        FreqblogTrack result,     // null if not found

        // queued | processing | deferred | unavailable | ingest_limit_reached | over_limit | invalid_no_query | null
        String backfillStatus,
        Boolean terminal,         // true when backfill_status = unavailable
        String reason,            // not_on_streaming | no_preview_audio | ingest_failed | ingested_unmatched
        Integer retryAfterDays
) {
    public static BulkTrackResult fromCache(BulkLookupItem item, FreqblogTrack cached) {
        return new BulkTrackResult(item.track(), item.artist(), item.isrc(), true, cached, null, null, null, null);
    }

    /** Remembered as permanently unavailable, not asked again yet. */
    public static BulkTrackResult unavailable(BulkLookupItem item) {
        return new BulkTrackResult(item.track(), item.artist(), item.isrc(), false, null, "unavailable", true, null, null);
    }

    public static BulkTrackResult notFound(BulkLookupItem item) {
        return new BulkTrackResult(item.track(), item.artist(), item.isrc(), false, null, null, null, null, null);
    }
}
