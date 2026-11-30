package com.meli.moodify.freqblog;

import com.meli.moodify.freqblog.dto.BulkTrackResult;
import com.meli.moodify.freqblog.dto.GenreShare;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The one rule for top genres (home, statistics, music profile): FreqBlog's genre of each track. */
public final class TopGenres {

    private static final Set<String> UPPERCASE_WORDS = Set.of("uk", "us", "r&b", "edm", "idm", "dnb", "lofi", "lo-fi");

    private TopGenres() {
    }

    /** One point per found track with a genre, most common first; ties go to the genre that appears first. */
    public static List<GenreShare> of(List<BulkTrackResult> results) {
        Map<String, Integer> counts = new LinkedHashMap<>(); // insertion order = first appearance
        Map<String, String> names = new LinkedHashMap<>();
        for (BulkTrackResult result : results) {
            String genre = result.found() && result.result() != null ? result.result().genre() : null;
            if (genre == null || genre.isBlank()) {
                continue;
            }
            String key = genre.trim().toLowerCase(Locale.ROOT).replace('-', ' ');
            counts.merge(key, 1, Integer::sum);
            names.putIfAbsent(key, displayName(genre.trim()));
        }
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()) // stable: ties keep their order
                .map(e -> new GenreShare(names.get(e.getKey()), (int) Math.round(e.getValue() * 100.0 / total)))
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
