package com.meli.music_site.freqblog.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

/**
 * Response of FreqBlog's POST /bulk endpoint.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record BulkLookupResponse(
        List<BulkTrackResult> results,
        int found,
        int notFound,
        int requestsUsed,   // quota consumed by this call
        int skipped,        // over_limit / invalid_no_query items, not charged
        String hint         // only set when most items are still queued/processing
) {
}
