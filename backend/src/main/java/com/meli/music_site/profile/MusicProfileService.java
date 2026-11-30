package com.meli.music_site.profile;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.music_site.freqblog.FreqblogService;
import com.meli.music_site.freqblog.dto.BulkLookupItem;
import com.meli.music_site.freqblog.dto.BulkTrackResult;
import com.meli.music_site.freqblog.dto.FreqblogTrack;
import com.meli.music_site.gemini.GeminiClient;
import com.meli.music_site.gemini.GeminiException;
import com.meli.music_site.profile.MusicProfilePrompt.GeneratedText;
import com.meli.music_site.spotify.SpotifyService;
import com.meli.music_site.spotify.TimeRange;
import com.meli.music_site.spotify.dto.Artist;
import com.meli.music_site.spotify.dto.Track;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

import static com.meli.music_site.spotify.dto.TopItems.itemsOf;

/**
 * Builds the music profile: collects the user's top artists and tracks of the last 6 months
 * (plus FreqBlog genres and audio features), lets Gemini write the text and saves the result per user.
 */
@Service
public class MusicProfileService {

    static final TimeRange TIME_RANGE = TimeRange.medium_term; // "last 6 months"
    static final int ARTIST_LIMIT = 20;
    static final int TRACK_LIMIT = 20;
    static final int GENRE_COUNT = 4;
    static final int SHOWN_ARTISTS = 4;

    private static final Logger log = LoggerFactory.getLogger(MusicProfileService.class);

    private final SpotifyService spotifyService;
    private final FreqblogService freqblogService;
    private final GeminiClient geminiClient;
    private final MusicProfileRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    /** Model, thinking level and timeout for the profile ({@code gemini.music-profile-*}). */
    private final GeminiClient.Options geminiOptions;

    /** Defaults when {@code gemini.music-profile-model} / {@code -timeout-seconds} are not set. */
    static final String DEFAULT_MODEL = "gemini-3.6-flash";
    static final int DEFAULT_TIMEOUT_SECONDS = 90;

    @Autowired
    public MusicProfileService(SpotifyService spotifyService, FreqblogService freqblogService,
            GeminiClient geminiClient, MusicProfileRepository repository, ObjectMapper objectMapper, Clock clock,
            @Value("${gemini.music-profile-model:" + DEFAULT_MODEL + "}") String model,
            @Value("${gemini.music-profile-thinking-level:}") String thinkingLevel,
            @Value("${gemini.music-profile-timeout-seconds:" + DEFAULT_TIMEOUT_SECONDS + "}") int timeoutSeconds) {
        this.spotifyService = spotifyService;
        this.freqblogService = freqblogService;
        this.geminiClient = geminiClient;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.geminiOptions = new GeminiClient.Options(model, thinkingLevel, null, timeoutSeconds);
    }

    MusicProfileService(SpotifyService spotifyService, FreqblogService freqblogService, GeminiClient geminiClient,
            MusicProfileRepository repository, ObjectMapper objectMapper, Clock clock) {
        this(spotifyService, freqblogService, geminiClient, repository, objectMapper, clock, DEFAULT_MODEL,
                null, DEFAULT_TIMEOUT_SECONDS);
    }

    /** Saved profile of the user, or a new one when there is none or {@code regenerate} is set. */
    public MusicProfile getProfile(String token, String userId, boolean regenerate) {
        if (!regenerate) {
            MusicProfile saved = repository.findById(userId).map(this::read).orElse(null);
            if (saved != null) {
                return saved;
            }
        }
        log.info("Music profile of {}: {}, gathering top {} artists and {} tracks from Spotify and their audio "
                + "features from FreqBlog...", userId, regenerate ? "regenerating" : "no saved profile",
                ARTIST_LIMIT, TRACK_LIMIT);
        MusicProfile profile = generate(token);
        repository.save(new MusicProfileEntry(userId, write(profile), profile.createdAt()));
        return profile;
    }

    private MusicProfile generate(String token) {
        List<Artist> artists = itemsOf(spotifyService.getTopArtists(token, TIME_RANGE, ARTIST_LIMIT, 0));
        List<Track> tracks = itemsOf(spotifyService.getTopTracks(token, TIME_RANGE, TRACK_LIMIT, 0));
        if (artists.isEmpty() && tracks.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Not enough listening data yet to write a profile");
        }
        List<FreqblogTrack> features = audioFeatures(tracks);
        List<String> genres = TopGenres.of(artists, features, GENRE_COUNT);
        String prompt = MusicProfilePrompt.build(artists, tracks, features, genres);
        GeminiClient.Answer answer = geminiClient.generate(MusicProfilePrompt.SYSTEM_INSTRUCTION, prompt,
                MusicProfilePrompt.RESPONSE_SCHEMA, geminiOptions);
        GeneratedText text = parse(answer.json());

        List<MusicProfile.ArtistRef> shownArtists = artists.stream().limit(SHOWN_ARTISTS)
                .map(a -> new MusicProfile.ArtistRef(a.name(), a.imageUrl()))
                .toList();
        MusicProfile.TrackRef signature = tracks.isEmpty() ? null : trackRef(tracks.getFirst());

        return new MusicProfile(text.title(), text.paragraphs(), text.tags(), shownArtists, artists.size(),
                genres, signature, clock.instant());
    }

    /** Audio features of the top tracks; the profile still works without them (FreqBlog down, quota used up...). */
    private List<FreqblogTrack> audioFeatures(List<Track> tracks) {
        if (tracks.isEmpty()) {
            return List.of();
        }
        try {
            List<BulkLookupItem> items = tracks.stream().map(t -> new BulkLookupItem(t.name(),
                    t.firstArtistName().isEmpty() ? null : t.firstArtistName(),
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

    private static MusicProfile.TrackRef trackRef(Track track) {
        return new MusicProfile.TrackRef(track.name(), track.artistNames(), track.coverUrl());
    }

    /** Gemini's answer, trimmed and cut to the expected number of paragraphs and tags. */
    private GeneratedText parse(String json) {
        GeneratedText text = GeminiClient.readAnswer(objectMapper, json, GeneratedText.class);
        if (isBlank(text.title()) || text.paragraphs() == null || text.paragraphs().isEmpty()) {
            throw new GeminiException(GeminiException.Reason.FAILED, "Gemini returned an incomplete profile");
        }
        return new GeneratedText(text.title().trim(),
                trimmed(text.paragraphs(), MusicProfilePrompt.PARAGRAPH_COUNT),
                trimmed(text.tags(), MusicProfilePrompt.TAG_COUNT));
    }

    private static List<String> trimmed(List<String> values, int max) {
        return values == null ? List.of()
                : values.stream().filter(v -> !isBlank(v)).map(String::trim).limit(max).toList();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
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
