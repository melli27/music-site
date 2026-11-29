package com.meli.music_site.playlist;

import com.meli.music_site.spotify.dto.Track;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Compares songs by name: Gemini only knows title and artist, Spotify writes them slightly differently
 * ("- Remastered 2009", "feat. X", accents).
 */
final class SongMatcher {

    private SongMatcher() {
    }

    /** First search result with a similar title by one of the given artists, null if none fits. */
    static Track firstMatch(List<Track> results, String title, String artist) {
        String wantedTitle = normalize(title);
        List<String> wantedArtists = splitArtists(artist);
        return results.stream()
                .filter(t -> t != null && t.id() != null && t.name() != null)
                .filter(t -> similar(normalize(t.name()), wantedTitle))
                .filter(t -> t.artists() != null && t.artists().stream().map(a -> normalize(a.name()))
                        .anyMatch(name -> wantedArtists.stream().anyMatch(w -> similar(name, w))))
                .findFirst()
                .orElse(null);
    }

    /** "Art Blakey & The Jazz Messengers feat. X" -> [full name, "art blakey", "the jazz messengers", "x"] */
    static List<String> splitArtists(String artist) {
        Set<String> parts = new LinkedHashSet<>();
        parts.add(normalize(artist));
        Arrays.stream(artist.split("(?i),|&| feat\\.? | ft\\.? | featuring | x | and "))
                .map(SongMatcher::normalize).filter(s -> !s.isEmpty()).forEach(parts::add);
        return List.copyOf(parts);
    }

    /**
     * Lower case, without accents, version suffixes ("- Remastered 2009", "(feat. X)") and punctuation,
     * so the same song from Gemini and Spotify compares equal.
     */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        s = s.replaceAll("\\s+-\\s+.*$", "").replaceAll("[(\\[].*?[)\\]]", "");
        return s.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Same key for the same song by its main artist, whatever version or spelling. */
    static String songKey(String name, String artist) {
        String first = artist == null ? "" : artist.split(",")[0];
        return normalize(name) + "|" + normalize(first);
    }

    static String songKey(Track track) {
        return songKey(track.name(), track.firstArtistName());
    }

    private static boolean similar(String a, String b) {
        return !a.isEmpty() && !b.isEmpty() && (a.equals(b) || a.contains(b) || b.contains(a));
    }
}
