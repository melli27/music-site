package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record SpotifyUser(
        String country,
        String displayName,
        String email,
        ExternalUrls externalUrls,
        Followers followers,
        String href,
        String id,
        List<Image> images,
        String product,
        String type,
        String uri
) {
}
