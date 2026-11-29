package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.Comparator;
import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record Image(String url, Integer height, Integer width) {

    /** Smallest width that still looks sharp in a list / avatar. */
    static final int THUMBNAIL_WIDTH = 160;

    /** URL of the smallest image that is at least 160 px wide (or the largest there is), null if none. */
    public static String thumbnailUrl(List<Image> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        List<Image> sorted = images.stream()
                .sorted(Comparator.comparingInt(i -> i.width() == null ? 0 : i.width())).toList();
        return sorted.stream().filter(i -> i.width() != null && i.width() >= THUMBNAIL_WIDTH).findFirst()
                .orElse(sorted.getLast()).url();
    }
}
