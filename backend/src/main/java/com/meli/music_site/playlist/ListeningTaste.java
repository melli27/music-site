package com.meli.music_site.playlist;

import com.meli.music_site.spotify.dto.Artist;
import com.meli.music_site.spotify.dto.Track;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the user listens to: lines for the Gemini prompt and the songs used for the "known" label.
 *
 * @param artistLines top artists with up to 2 genres, e.g. "Khruangbin (psychedelic soul, neo-soul)"
 * @param trackLines  top tracks as "title - artists"
 * @param trackIds    Spotify ids of all known tracks (top tracks of all time ranges, recently played)
 * @param songKeys    {@link SongMatcher#songKey} of the same tracks, so other versions count as known too
 */
record ListeningTaste(List<String> artistLines, List<String> trackLines, Set<String> trackIds,
        Set<String> songKeys) {

    static final int PROMPT_TRACKS = 30;

    /**
     * @param topArtists artists for the prompt
     * @param topTracks  tracks for the prompt (the first {@value #PROMPT_TRACKS})
     * @param known      every track the user listens to (including {@code topTracks})
     */
    static ListeningTaste of(List<Artist> topArtists, List<Track> topTracks, List<Track> known) {
        List<String> artistLines = topArtists.stream()
                .map(a -> a.genres() == null || a.genres().isEmpty() ? a.name()
                        : a.name() + " (" + String.join(", ", a.genres().stream().limit(2).toList()) + ")")
                .toList();
        List<String> trackLines = topTracks.stream().limit(PROMPT_TRACKS)
                .map(t -> t.name() + " - " + t.artistNames()).toList();
        Set<String> ids = known.stream().map(Track::id).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> keys = known.stream().map(SongMatcher::songKey).collect(Collectors.toSet());
        return new ListeningTaste(artistLines, trackLines, ids, keys);
    }

    boolean knows(Track track) {
        return trackIds.contains(track.id()) || songKeys.contains(SongMatcher.songKey(track));
    }
}
