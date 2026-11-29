package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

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

    /** All artist names, comma separated ("" if there are none). */
    public String artistNames() {
        return artists == null ? ""
                : artists.stream().map(Artist::name).filter(Objects::nonNull).collect(Collectors.joining(", "));
    }

    /** Main artist ("" if there is none). */
    public String firstArtistName() {
        return artists == null || artists.isEmpty() || artists.getFirst().name() == null ? ""
                : artists.getFirst().name();
    }

    /** Album cover as a thumbnail, null if there is none. */
    public String coverUrl() {
        return Image.thumbnailUrl(album == null ? null : album.images());
    }
}
