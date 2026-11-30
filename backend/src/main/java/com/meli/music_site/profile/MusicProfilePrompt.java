package com.meli.music_site.profile;

import com.meli.music_site.freqblog.dto.FreqblogTrack;
import com.meli.music_site.spotify.dto.Artist;
import com.meli.music_site.spotify.dto.Track;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** What Gemini is told to write the music profile: instruction, answer schema and the listening data. */
final class MusicProfilePrompt {

    static final int PARAGRAPH_COUNT = 3;
    static final int TAG_COUNT = 4;

    static final String SYSTEM_INSTRUCTION = """
            You write vivid, warm and slightly witty music personality profiles for a listening-stats app.
            Rules:
            - Write in English and address the listener as "you".
            - Be specific: name artists and songs from the data and describe what they have in common
              (sound, mood, era, energy) instead of staying general.
            - Base every statement on the data you are given. Never invent artists, songs, genres or facts.
            - The data contains no listening times: never mention times of day or when the person listens.
            - Do not quote numbers or percentages; turn them into impressions.
            - Avoid clichés like "eclectic taste" or "musical journey".
            """;

    /** Gemini structured output schema (OpenAPI subset). */
    static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "OBJECT",
            "properties", Map.of(
                    "title", Map.of("type", "STRING",
                            "description",
                            "Playful listener-type name, 2-6 words, starting with \"The\", e.g. \"The Genre-Hopping Daydreamer\". No time of day."),
                    "paragraphs", Map.of("type", "ARRAY",
                            "description",
                            "Exactly 3 paragraphs of 3-5 sentences (70-100 words each). The first describes the core sound and names 2-3 top artists; the second picks out favourite songs and what they reveal (mood, energy, tempo, acoustic vs. electronic); the third points out a notable contrast or pattern (genre mix, mainstream vs. niche, old vs. new releases) and ends with a playful one-line summary of the listener.",
                            "items", Map.of("type", "STRING"),
                            "minItems", PARAGRAPH_COUNT, "maxItems", PARAGRAPH_COUNT),
                    "tags", Map.of("type", "ARRAY",
                            "description",
                            "Exactly 4 short listener traits, 1-2 words each, Title Case, e.g. \"Atmospheric\", \"Genre Hopper\", \"Loyal Listener\". No time-of-day tags.",
                            "items", Map.of("type", "STRING"),
                            "minItems", TAG_COUNT, "maxItems", TAG_COUNT)),
            "required", List.of("title", "paragraphs", "tags"),
            "propertyOrdering", List.of("title", "paragraphs", "tags"));

    /** Gemini's answer, matching {@link #RESPONSE_SCHEMA}. */
    record GeneratedText(String title, List<String> paragraphs, List<String> tags) {
    }

    private MusicProfilePrompt() {
    }

    static String build(List<Artist> artists, List<Track> tracks, List<FreqblogTrack> features,
            List<String> genres) {
        StringBuilder prompt = new StringBuilder(
                "Write a music profile from this listening data of the last 6 months.\n\n");

        prompt.append("Top artists (most listened first):\n");
        for (int i = 0; i < artists.size(); i++) {
            Artist a = artists.get(i);
            prompt.append(i + 1).append(". ").append(a.name());
            if (a.genres() != null && !a.genres().isEmpty()) {
                prompt.append(" (").append(String.join(", ", a.genres().stream().limit(3).toList())).append(')');
            }
            prompt.append('\n');
        }

        prompt.append("\nTop tracks (most listened first):\n");
        for (int i = 0; i < tracks.size(); i++) {
            Track t = tracks.get(i);
            prompt.append(i + 1).append(". ").append(t.name()).append(" - ").append(t.artistNames());
            String year = releaseYear(t);
            if (year != null) {
                prompt.append(" (").append(year).append(')');
            }
            prompt.append('\n');
        }

        if (!genres.isEmpty()) {
            prompt.append("\nMost common genres: ").append(String.join(", ", genres)).append('\n');
        }

        Integer popularity = average(artists, a -> a.popularity() == null ? null : a.popularity().doubleValue(), 1);
        if (popularity != null) {
            prompt.append("Average artist popularity on Spotify (0 = niche, 100 = mainstream): ").append(popularity)
                    .append('\n');
        }

        List<Integer> years = tracks.stream().map(MusicProfilePrompt::releaseYear).filter(Objects::nonNull)
                .map(Integer::parseInt).sorted().toList();
        if (!years.isEmpty()) {
            prompt.append("Release years of the top tracks: oldest ").append(years.getFirst())
                    .append(", median ").append(years.get(years.size() / 2))
                    .append(", newest ").append(years.getLast()).append('\n');
        }

        if (!features.isEmpty()) {
            appendAudioFeatures(prompt, features);
        }
        return prompt.toString();
    }

    private static void appendAudioFeatures(StringBuilder prompt, List<FreqblogTrack> features) {
        prompt.append("\nAverage audio features of the top tracks (0-100):\n");
        appendFeature(prompt, "Energy", average(features, FreqblogTrack::energy, 100));
        appendFeature(prompt, "Positivity (valence)", average(features, FreqblogTrack::valence, 100));
        appendFeature(prompt, "Danceability", average(features, FreqblogTrack::danceability, 100));
        appendFeature(prompt, "Acousticness", average(features, FreqblogTrack::acousticness, 100));
        appendFeature(prompt, "Instrumentalness", average(features, FreqblogTrack::instrumentalness, 100));
        Integer bpm = average(features, FreqblogTrack::bpm, 1);
        if (bpm != null) {
            prompt.append("- Tempo: about ").append(bpm).append(" BPM\n");
        }
        String moods = features.stream().map(FreqblogTrack::mood).filter(m -> m != null && !m.isBlank())
                .collect(Collectors.groupingBy(m -> m.trim().toLowerCase(Locale.ROOT), LinkedHashMap::new,
                        Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(3).map(Map.Entry::getKey).collect(Collectors.joining(", "));
        if (!moods.isEmpty()) {
            prompt.append("- Most common moods: ").append(moods).append('\n');
        }
    }

    private static void appendFeature(StringBuilder prompt, String label, Integer value) {
        if (value != null) {
            prompt.append("- ").append(label).append(": ").append(value).append('\n');
        }
    }

    private static <T> Integer average(List<T> items, Function<T, Double> value, int scale) {
        double[] values = items.stream().map(value).filter(Objects::nonNull).mapToDouble(Double::doubleValue).toArray();
        return values.length == 0 ? null : (int) Math.round(Arrays.stream(values).average().orElse(0) * scale);
    }

    private static String releaseYear(Track track) {
        String date = track.album() == null ? null : track.album().releaseDate();
        return date != null && date.length() >= 4 && date.substring(0, 4).chars().allMatch(Character::isDigit)
                ? date.substring(0, 4)
                : null;
    }
}
