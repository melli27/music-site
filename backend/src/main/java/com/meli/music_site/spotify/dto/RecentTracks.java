package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record RecentTracks(
        String href,
        int limit,
        String next,
        Cursors cursors,
        Integer total,
        List<PlayHistoryItem> items
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cursors(String after, String before) {
    }
}
