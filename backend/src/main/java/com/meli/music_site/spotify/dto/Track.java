package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record Track(
        Album album,
        List<Artist> artists,
        Integer discNumber,
        Integer durationMs,
        Boolean explicit,
        ExternalIds externalIds,
        ExternalUrls externalUrls,
        String href,
        String id,
        Boolean isPlayable,
        String name,
        Integer popularity,
        String previewUrl,
        Integer trackNumber,
        String type,
        String uri,
        Boolean isLocal
) {
}
