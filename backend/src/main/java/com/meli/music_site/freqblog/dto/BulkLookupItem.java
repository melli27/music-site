package com.meli.music_site.freqblog.dto;

/**
 * One item of a FreqBlog POST /bulk request.
 * Needs at least {@code track} or {@code isrc}; ISRC is tried first (exact), the name is the fallback.
 */
public record BulkLookupItem(
        String track,
        String artist,
        String isrc
) {
    public boolean hasQuery() {
        return (track != null && !track.isBlank()) || (isrc != null && !isrc.isBlank());
    }
}
