package com.meli.music_site.profile;

import java.time.Instant;
import java.util.List;

/**
 * AI-written listener profile plus the data it was built from (shown next to it).
 *
 * @param title        listener type, e.g. "The Genre-Hopping Daydreamer"
 * @param paragraphs   the profile text
 * @param tags         short traits
 * @param topArtists   first few top artists (avatars)
 * @param artistCount  number of top artists the profile is based on
 * @param topGenres    most common genres
 * @param signatureTrack the #1 top track, null if there is none
 */
public record MusicProfile(
        String title,
        List<String> paragraphs,
        List<String> tags,
        List<ArtistRef> topArtists,
        int artistCount,
        List<String> topGenres,
        TrackRef signatureTrack,
        Instant createdAt
) {
    public record ArtistRef(String name, String imageUrl) {
    }

    public record TrackRef(String name, String artist, String imageUrl) {
    }
}
