package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
/** Spotify paging object (top items, playlists, ...). */
public record TopItems<T>(
        String href,
        int limit,
        String next,
        int offset,
        String previous,
        int total,
        List<T> items
) {
}
