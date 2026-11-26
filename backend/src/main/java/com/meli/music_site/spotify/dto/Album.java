package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record Album(
        String albumType,
        List<Artist> artists,
        ExternalUrls externalUrls,
        String href,
        String id,
        List<Image> images,
        String name,
        String releaseDate,
        String releaseDatePrecision,
        Integer totalTracks,
        String type,
        String uri
) {
}
