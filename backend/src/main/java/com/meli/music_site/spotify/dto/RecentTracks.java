package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;
import java.util.Objects;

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

    /** The played tracks (null response = empty list). */
    public static List<Track> tracksOf(RecentTracks recent) {
        return recent == null || recent.items() == null ? List.of()
                : recent.items().stream().map(PlayHistoryItem::track).filter(Objects::nonNull).toList();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cursors(String after, String before) {
    }
}
