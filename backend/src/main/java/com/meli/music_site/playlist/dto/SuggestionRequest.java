package com.meli.music_site.playlist.dto;

import java.util.List;

/**
 * What the playlist should sound like. The backend keeps no state: for "more suggestions" the
 * frontend sends the current tracks along, so Gemini continues in the same style.
 *
 * @param prompt      the user's description, e.g. "Jazz for Saturday night, 130 BPM"
 * @param refinements later adjustments, e.g. "darker", "more vocals" (latest wins)
 * @param useTaste    send the user's top artists and tracks to Gemini
 * @param familiarity known songs vs. discoveries (only with {@code useTaste})
 * @param count       number of tracks to return
 * @param current     tracks already in the playlist: not repeated, style is continued
 * @param removed     tracks the user removed: never suggested again
 */
public record SuggestionRequest(
        String prompt,
        List<String> refinements,
        boolean useTaste,
        Familiarity familiarity,
        int count,
        List<TrackHint> current,
        List<TrackHint> removed
) {

    /** A track by name, as Gemini knows it. */
    public record TrackHint(String name, String artist) {

        /** The hints with name and artist (null list = empty). */
        public static List<TrackHint> valid(List<TrackHint> hints) {
            return hints == null ? List.of()
                    : hints.stream().filter(h -> h != null && notBlank(h.name()) && notBlank(h.artist())).toList();
        }

        private static boolean notBlank(String s) {
            return s != null && !s.isBlank();
        }
    }
}
