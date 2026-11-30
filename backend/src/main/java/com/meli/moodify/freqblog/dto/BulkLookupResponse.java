package com.meli.moodify.freqblog.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import com.meli.moodify.freqblog.TopGenres;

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

    /** Genres of the found tracks, most common first. Added by the backend, not part of FreqBlog's answer. */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public List<GenreShare> topGenres() {
        return results == null ? List.of() : TopGenres.of(results);
    }
}
