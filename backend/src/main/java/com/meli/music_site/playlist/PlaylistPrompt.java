package com.meli.music_site.playlist;

import com.meli.music_site.playlist.dto.Familiarity;
import com.meli.music_site.playlist.dto.SuggestionRequest;
import com.meli.music_site.playlist.dto.SuggestionRequest.TrackHint;
import com.meli.music_site.playlist.dto.Suggestions.Detail;

import java.util.List;
import java.util.Map;

/** What Gemini is told to pick songs: instruction, answer schema and the user's request. */
final class PlaylistPrompt {

    static final int DETAIL_COUNT = 4;

    static final String SYSTEM_INSTRUCTION = """
            You are a music curator who builds playlists for a Spotify app.
            Rules:
            - Only suggest real, existing songs that are available on Spotify. Never invent songs.
            - Use the exact official song title and the main artist name as listed on Spotify.
            - No duplicates, no karaoke, cover or tribute versions unless asked for.
            - Follow the request closely: genre, mood, occasion, tempo/BPM, era, language.
            - Mix different artists; at most 2 songs per artist unless the request asks for one artist.
            - Order the songs so the playlist flows well.
            """;

    /** Gemini structured output schema (OpenAPI subset). */
    static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "OBJECT",
            "properties", Map.of(
                    "name", Map.of("type", "STRING",
                            "description", "Short, catchy playlist name, 2-5 words, in the language of the request."),
                    "detected", Map.of("type", "ARRAY",
                            "description", "Up to 4 things you understood from the request, e.g. "
                                    + "{label: \"Genre\", value: \"Techno\"}, {label: \"Tempo\", value: \"128-132 BPM\"}, "
                                    + "{label: \"Occasion\", value: \"Party\"}. Labels from: Genre, Mood, Tempo, Occasion, "
                                    + "Era, Vocals, Language. Short English values. Only what the request says or clearly implies.",
                            "items", Map.of("type", "OBJECT",
                                    "properties", Map.of(
                                            "label", Map.of("type", "STRING"),
                                            "value", Map.of("type", "STRING")),
                                    "required", List.of("label", "value")),
                            "maxItems", DETAIL_COUNT),
                    // maxItems: an open-ended array can make the model loop until the token limit
                    "tracks", Map.of("type", "ARRAY",
                            "maxItems", PlaylistPromptService.MAX_COUNT + PlaylistPromptService.MAX_COUNT / 3,
                            "items", Map.of("type", "OBJECT",
                                    "properties", Map.of(
                                            "title", Map.of("type", "STRING"),
                                            "artist", Map.of("type", "STRING", "description", "Main artist only")),
                                    "required", List.of("title", "artist"),
                                    "propertyOrdering", List.of("title", "artist")))),
            "required", List.of("name", "detected", "tracks"),
            "propertyOrdering", List.of("name", "detected", "tracks"));

    /** Gemini's answer, matching {@link #RESPONSE_SCHEMA}. */
    record GeneratedPlaylist(String name, List<Detail> detected, List<GeneratedTrack> tracks) {
    }

    record GeneratedTrack(String title, String artist) {
    }

    private PlaylistPrompt() {
    }

    /** Songs to ask for: a few extra, because some are not found on Spotify. */
    static int songsToAsk(int count) {
        return count + Math.max(3, count / 3);
    }

    /**
     * @param prompt the user's description, already trimmed
     * @param taste  null = don't use the listening history
     */
    static String build(String prompt, SuggestionRequest request, int count, ListeningTaste taste) {
        StringBuilder text = new StringBuilder("Build a playlist for this request:\n\"")
                .append(prompt).append("\"\n");

        List<String> refinements = request.refinements() == null ? List.of()
                : request.refinements().stream().filter(r -> r != null && !r.isBlank()).map(String::trim).toList();
        if (!refinements.isEmpty()) {
            text.append(
                    "\nAdjustments the listener asked for afterwards (apply all, the last one wins on conflicts):\n");
            refinements.forEach(r -> text.append("- ").append(r).append('\n'));
        }

        text.append("\nSuggest ").append(songsToAsk(count)).append(" songs.\n");

        if (taste != null) {
            appendTaste(text, taste, request.familiarity() == null ? Familiarity.MIX : request.familiarity());
        }

        List<TrackHint> current = TrackHint.valid(request.current());
        if (!current.isEmpty()) {
            text.append(
                    "\nThe playlist already contains these songs. Continue in the same style and don't repeat them:\n");
            appendSongs(text, current);
        }
        List<TrackHint> removed = TrackHint.valid(request.removed());
        if (!removed.isEmpty()) {
            text.append("\nThe listener removed these songs, don't suggest them again:\n");
            appendSongs(text, removed);
        }
        return text.toString();
    }

    private static void appendTaste(StringBuilder text, ListeningTaste taste, Familiarity familiarity) {
        text.append("\nThe listener's taste, from their Spotify history (use it to pick songs they will like):\n");
        text.append("Top artists: ").append(String.join(", ", taste.artistLines())).append('\n');
        text.append("Top tracks:\n");
        taste.trackLines().forEach(t -> text.append("- ").append(t).append('\n'));
        text.append('\n').append(switch (familiarity) {
            case KNOWN -> "Mostly pick songs the listener already knows: songs from their top tracks and other "
                    + "songs by their top artists, as long as they fit the request.";
            case MIX -> "Mix about half songs the listener knows (top tracks, top artists) with half new "
                    + "discoveries that fit their taste and the request.";
            case NEW -> "Only pick songs the listener probably doesn't know yet: none of their top tracks and "
                    + "mostly artists that are not in their top artists, but in a style they will like.";
        }).append('\n');
    }

    private static void appendSongs(StringBuilder text, List<TrackHint> songs) {
        songs.forEach(h -> text.append("- ").append(h.name()).append(" - ").append(h.artist()).append('\n'));
    }
}
