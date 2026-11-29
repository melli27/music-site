package com.meli.music_site.profile;

import com.meli.music_site.freqblog.dto.FreqblogTrack;
import com.meli.music_site.spotify.dto.Artist;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Most common genres of the user's top artists and tracks, formatted for display. */
final class TopGenres {

    private static final Set<String> UPPERCASE_WORDS = Set.of("uk", "us", "r&b", "edm", "idm", "dnb", "lofi", "lo-fi");

    private TopGenres() {
    }

    /**
     * Spotify artist genres and FreqBlog track genres count one point each, ties are broken by first
     * appearance (artists in rank order come first).
     */
    static List<String> of(List<Artist> artists, List<FreqblogTrack> features, int count) {
        List<String> all = new ArrayList<>();
        artists.stream().filter(a -> a.genres() != null).forEach(a -> all.addAll(a.genres()));
        features.forEach(f -> all.add(f.genre()));

        Map<String, Integer> scores = new LinkedHashMap<>(); // insertion order = first appearance
        Map<String, String> names = new LinkedHashMap<>();
        for (String genre : all) {
            if (genre == null || genre.isBlank()) {
                continue;
            }
            String key = genre.trim().toLowerCase(Locale.ROOT).replace('-', ' ');
            scores.merge(key, 1, Integer::sum);
            names.putIfAbsent(key, displayName(genre.trim()));
        }
        List<String> keys = new ArrayList<>(scores.keySet());
        return keys.stream()
                .sorted(Comparator.comparingInt((String k) -> -scores.get(k)).thenComparingInt(keys::indexOf))
                .limit(count)
                .map(names::get)
                .toList();
    }

    /** "uk hip hop" -> "UK Hip Hop", "neo-soul" -> "Neo-Soul"; mixed-case names are kept. */
    static String displayName(String genre) {
        if (!genre.equals(genre.toLowerCase(Locale.ROOT))) {
            return genre;
        }
        return Arrays.stream(genre.split(" "))
                .map(word -> UPPERCASE_WORDS.contains(word) ? word.toUpperCase(Locale.ROOT)
                        : Arrays.stream(word.split("-", -1)).map(TopGenres::capitalize)
                                .collect(Collectors.joining("-")))
                .collect(Collectors.joining(" "));
    }

    private static String capitalize(String word) {
        return word.isEmpty() ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }
}
