package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record Playlist(
        String id,
        String name,
        String description,
        List<Image> images,
        ExternalUrls externalUrls,
        Owner owner,
        // Spotify renamed "tracks" to "items" on playlist objects; accept both
        @JsonAlias({"tracks", "items"}) TracksRef tracks,
        String uri
) {

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Owner(String id, String displayName) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TracksRef(String href, int total) {
    }
}
