package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record Artist(
        ExternalUrls externalUrls,
        Followers followers,
        List<String> genres,
        String href,
        String id,
        List<Image> images,
        String name,
        Integer popularity,
        String type,
        String uri
) {

    /** Artist picture as a thumbnail, null if there is none. */
    public String imageUrl() {
        return Image.thumbnailUrl(images);
    }
}
