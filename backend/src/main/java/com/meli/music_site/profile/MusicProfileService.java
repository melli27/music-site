package com.meli.music_site.profile;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.music_site.freqblog.FreqblogService;
import com.meli.music_site.freqblog.dto.BulkLookupItem;
import com.meli.music_site.freqblog.dto.BulkTrackResult;
import com.meli.music_site.freqblog.dto.FreqblogTrack;
import com.meli.music_site.spotify.SpotifyService;
import com.meli.music_site.spotify.TimeRange;
import com.meli.music_site.spotify.dto.Artist;
import com.meli.music_site.spotify.dto.Image;
import com.meli.music_site.spotify.dto.TopItems;
import com.meli.music_site.spotify.dto.Track;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Builds the music profile: collects the user's top artists and tracks of the
 * last 6 months
 * (plus FreqBlog genres and audio features), lets Gemini write the text and
 * saves the result per user.
 */
@Service
public class MusicProfileService {

    static final TimeRange TIME_RANGE = TimeRange.medium_term; // "last 6 months"
    static final int ARTIST_LIMIT = 20;
    static final int TRACK_LIMIT = 20;
    static final int GENRE_COUNT = 4;
    static final int SHOWN_ARTISTS = 4;
    static final int PARAGRAPH_COUNT = 2;
    static final int TAG_COUNT = 4;

    private static final Logger log = LoggerFactory.getLogger(MusicProfileService.class);

    static final String SYSTEM_INSTRUCTION = """
            You write short, warm and slightly witty music personality profiles for a listening-stats app.
            Rules:
            - Write in English and address the listener as "you".
            - Base every statement on the data you are given. Never invent artists, songs, genres or facts.
            - The data contains no listening times: never mention times of day or when the person listens
              (no "night owl", "late-night", "evening", "morning", "commute" and similar).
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
                            "Exactly 2 paragraphs of 2-3 sentences (max. 60 words each). The first describes the core sound and names 2-3 top artists; the second points out a notable contrast or pattern (genre mix, mainstream vs. niche, old vs. new releases).",
                            "items", Map.of("type", "STRING"),
                            "minItems", PARAGRAPH_COUNT, "maxItems", PARAGRAPH_COUNT),
                    "tags", Map.of("type", "ARRAY",
                            "description",
                            "Exactly 4 short listener traits, 1-2 words each, Title Case, e.g. \"Atmospheric\", \"Genre Hopper\", \"Loyal Listener\". No time-of-day tags.",
                            "items", Map.of("type", "STRING"),
                            "minItems", TAG_COUNT, "maxItems", TAG_COUNT)),
            "required", List.of("title", "paragraphs", "tags"),
            "propertyOrdering", List.of("title", "paragraphs", "tags"));

    private final SpotifyService spotifyService;
    private final FreqblogService freqblogService;
    private final GeminiClient geminiClient;
    private final MusicProfileRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public MusicProfileService(SpotifyService spotifyService, FreqblogService freqblogService,
            GeminiClient geminiClient,
            MusicProfileRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.spotifyService = spotifyService;
        this.freqblogService = freqblogService;
        this.geminiClient = geminiClient;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * Saved profile of the user, or a new one when there is none or
     * {@code regenerate} is set.
     */
    public MusicProfile getProfile(String token, String userId, boolean regenerate) {
        if (!regenerate) {
            MusicProfile saved = repository.findById(userId).map(this::read).orElse(null);
            if (saved != null) {
                return saved;
            }
        }
        MusicProfile profile = generate(token);
        repository.save(new MusicProfileEntry(userId, write(profile), profile.createdAt()));
        return profile;
    }

    private MusicProfile generate(String token) {
        List<Artist> artists = items(spotifyService.getTopArtists(token, TIME_RANGE, ARTIST_LIMIT, 0));
        List<Track> tracks = items(spotifyService.getTopTracks(token, TIME_RANGE, TRACK_LIMIT, 0));
        if (artists.isEmpty() && tracks.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Not enough listening data yet to write a profile");
        }
        List<FreqblogTrack> features = audioFeatures(tracks);
        List<String> genres = topGenres(artists, features, GENRE_COUNT);

        String json = geminiClient.generateJson(SYSTEM_INSTRUCTION, buildPrompt(artists, tracks, features, genres),
                RESPONSE_SCHEMA);
        GeneratedText text = parse(json);

        List<MusicProfile.ArtistRef> shownArtists = artists.stream().limit(SHOWN_ARTISTS)
                .map(a -> new MusicProfile.ArtistRef(a.name(), imageUrl(a.images())))
                .toList();
        MusicProfile.TrackRef signature = tracks.isEmpty() ? null : trackRef(tracks.getFirst());

        return new MusicProfile(text.title().trim(), text.paragraphs(), text.tags(), shownArtists, artists.size(),
                genres, signature, clock.instant());
    }

    /**
     * Audio features of the top tracks; the profile still works without them
     * (FreqBlog down, quota used up...).
     */
    private List<FreqblogTrack> audioFeatures(List<Track> tracks) {
        if (tracks.isEmpty()) {
            return List.of();
        }
        try {
            List<BulkLookupItem> items = tracks.stream().map(t -> new BulkLookupItem(t.name(),
                    t.artists() == null || t.artists().isEmpty() ? null : t.artists().getFirst().name(),
                    t.externalIds() == null ? null : t.externalIds().isrc())).toList();
            return freqblogService.bulkLookup(items).results().stream()
                    .filter(BulkTrackResult::found)
                    .map(BulkTrackResult::result)
                    .filter(Objects::nonNull)
                    .toList();
        } catch (RuntimeException e) {
            log.warn("FreqBlog lookup failed, building the profile without audio features", e);
            return List.of();
        }
    }

    static String buildPrompt(List<Artist> artists, List<Track> tracks, List<FreqblogTrack> features,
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
            prompt.append(i + 1).append(". ").append(t.name()).append(" - ").append(artistNames(t));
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

        List<Integer> years = tracks.stream().map(MusicProfileService::releaseYear).filter(Objects::nonNull)
                .map(Integer::parseInt).sorted().toList();
        if (!years.isEmpty()) {
            prompt.append("Release years of the top tracks: oldest ").append(years.getFirst())
                    .append(", median ").append(years.get(years.size() / 2))
                    .append(", newest ").append(years.getLast()).append('\n');
        }

        if (!features.isEmpty()) {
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
        return prompt.toString();
    }

    private static void appendFeature(StringBuilder prompt, String label, Integer value) {
        if (value != null) {
            prompt.append("- ").append(label).append(": ").append(value).append('\n');
        }
    }

    /**
     * Most common genres: Spotify artist genres and FreqBlog track genres count one
     * point each,
     * ties are broken by first appearance (artists in rank order come first).
     */
    static List<String> topGenres(List<Artist> artists, List<FreqblogTrack> features, int count) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        List<String> all = new ArrayList<>();
        artists.forEach(a -> {
            if (a.genres() != null) {
                all.addAll(a.genres());
            }
        });
        features.forEach(f -> all.add(f.genre()));
        for (String genre : all) {
            if (genre == null || genre.isBlank()) {
                continue;
            }
            String key = genre.trim().toLowerCase(Locale.ROOT).replace('-', ' ');
            scores.merge(key, 1, Integer::sum);
            names.putIfAbsent(key, displayGenre(genre.trim()));
        }
        List<String> keys = new ArrayList<>(scores.keySet()); // insertion order = first appearance
        return keys.stream()
                .sorted(Comparator.comparingInt((String k) -> -scores.get(k)).thenComparingInt(keys::indexOf))
                .limit(count)
                .map(names::get)
                .toList();
    }

    private static final Set<String> UPPERCASE_WORDS = Set.of("uk", "us", "r&b", "edm", "idm", "dnb", "lofi", "lo-fi");

    /**
     * "uk hip hop" -> "UK Hip Hop", "neo-soul" -> "Neo-Soul"; mixed-case names are
     * kept.
     */
    static String displayGenre(String genre) {
        if (!genre.equals(genre.toLowerCase(Locale.ROOT))) {
            return genre;
        }
        return Arrays.stream(genre.split(" "))
                .map(word -> UPPERCASE_WORDS.contains(word) ? word.toUpperCase(Locale.ROOT)
                        : Arrays.stream(word.split("-", -1)).map(MusicProfileService::capitalize)
                                .collect(Collectors.joining("-")))
                .collect(Collectors.joining(" "));
    }

    private static String capitalize(String word) {
        return word.isEmpty() ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1);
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

    private static String artistNames(Track track) {
        return track.artists() == null ? ""
                : track.artists().stream().map(Artist::name).collect(Collectors.joining(", "));
    }

    private static MusicProfile.TrackRef trackRef(Track track) {
        return new MusicProfile.TrackRef(track.name(), artistNames(track),
                imageUrl(track.album() == null ? null : track.album().images()));
    }

    /** Smallest image that is at least 160 px (or the largest there is). */
    private static String imageUrl(List<Image> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        List<Image> sorted = images.stream()
                .sorted(Comparator.comparingInt(i -> i.width() == null ? 0 : i.width())).toList();
        return sorted.stream().filter(i -> i.width() != null && i.width() >= 160).findFirst()
                .orElse(sorted.getLast()).url();
    }

    private static <T> List<T> items(TopItems<T> page) {
        return page == null || page.items() == null ? List.of() : page.items();
    }

    record GeneratedText(String title, List<String> paragraphs, List<String> tags) {
    }

    private GeneratedText parse(String json) {
        try {
            GeneratedText text = objectMapper.readValue(json, GeneratedText.class);
            if (text.title() == null || text.title().isBlank() || text.paragraphs() == null
                    || text.paragraphs().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gemini returned an incomplete profile");
            }
            List<String> paragraphs = text.paragraphs().stream().filter(p -> p != null && !p.isBlank())
                    .map(String::trim).limit(PARAGRAPH_COUNT).toList();
            List<String> tags = text.tags() == null ? List.of()
                    : text.tags().stream().filter(t -> t != null && !t.isBlank())
                            .map(String::trim).limit(TAG_COUNT).toList();
            return new GeneratedText(text.title(), paragraphs, tags);
        } catch (JsonProcessingException e) {
            log.warn("Unreadable Gemini answer: {}", json, e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gemini returned invalid JSON");
        }
    }

    private MusicProfile read(MusicProfileEntry entry) {
        try {
            return objectMapper.readValue(entry.getProfileJson(), MusicProfile.class);
        } catch (JsonProcessingException e) {
            log.warn("Ignoring unreadable saved profile of {}", entry.getUserId(), e);
            return null; // generated again and overwritten
        }
    }

    private String write(MusicProfile profile) {
        try {
            return objectMapper.writeValueAsString(profile);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize music profile", e);
        }
    }
}
