package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import com.fasterxml.jackson.annotation.JsonProperty;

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
        TracksRef tracks,
        /*
         * Spotify renamed "tracks" to "items" on playlist objects, and some responses (e.g. creating a playlist)
         * contain both. Two fields instead of @JsonAlias: Jackson can't set a record field twice.
         * Only read from Spotify; the frontend gets "tracks".
         */
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) TracksRef items,
        String uri
) {

    public Playlist {
        if (tracks == null) {
            tracks = items;
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Owner(String id, String displayName) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TracksRef(String href, int total) {
    }
}
