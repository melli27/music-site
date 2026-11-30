package com.meli.moodify.playlist;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.moodify.gemini.GeminiClient;
import com.meli.moodify.gemini.GeminiException;
import com.meli.moodify.playlist.PlaylistPrompt.GeneratedPlaylist;
import com.meli.moodify.playlist.PlaylistPrompt.GeneratedTrack;
import com.meli.moodify.playlist.dto.SavePlaylistRequest;
import com.meli.moodify.playlist.dto.SavedPlaylist;
import com.meli.moodify.playlist.dto.SuggestionRequest;
import com.meli.moodify.playlist.dto.SuggestionRequest.TrackHint;
import com.meli.moodify.playlist.dto.Suggestions;
import com.meli.moodify.playlist.dto.Suggestions.Detail;
import com.meli.moodify.playlist.dto.Suggestions.SuggestedTrack;
import com.meli.moodify.spotify.SpotifyService;
import com.meli.moodify.spotify.TimeRange;
import com.meli.moodify.spotify.dto.Artist;
import com.meli.moodify.spotify.dto.Playlist;
import com.meli.moodify.spotify.dto.RecentTracks;
import com.meli.moodify.spotify.dto.Track;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import static com.meli.moodify.spotify.dto.TopItems.itemsOf;

/**
 * Playlist per prompt: Gemini picks songs (by name) for the user's description, the backend looks them
 * up on Spotify and marks the ones the user already knows.
 */
@Service
public class PlaylistPromptService {

    static final int MAX_PROMPT_LENGTH = 500;
    static final int MIN_COUNT = 1;
    static final int MAX_COUNT = 50;
    static final int MAX_SAVED_TRACKS = 200;
    static final int TASTE_ARTISTS = 30;
    /** Parallel Spotify calls; more would quickly run into Spotify's rate limit. */
    static final int SPOTIFY_THREADS = 8;

    /**
     * Answer cap: ~66 songs are about 2k tokens, plus thinking on "low". Without a cap a looping answer
     * ran for minutes; with it, Gemini stops early and the request fails fast instead.
     */
    static final int MAX_OUTPUT_TOKENS = 8192;
    /** Default model for suggestions: the page waits for it, so speed matters more than for the profile. */
    static final String DEFAULT_MODEL = "gemini-3.6-flash";
    /**
     * Per model: a healthy model answers in 5-15 s; one that takes longer is most likely overloaded,
     * so the next model of the fallback chain is asked instead of waiting.
     */
    static final int DEFAULT_TIMEOUT_SECONDS = 25;

    private static final Logger log = LoggerFactory.getLogger(PlaylistPromptService.class);

    private final SpotifyService spotifyService;
    private final GeminiClient geminiClient;
    private final ObjectMapper objectMapper;
    /**
     * Model, thinking level and answer cap. Gemini 3 thinks on "high" by default, which took minutes for a
     * song list; picking songs needs little reasoning, so "low" is enough (empty = the model's default).
     */
    private final GeminiClient.Options geminiOptions;
    private final ExecutorService pool = Executors.newFixedThreadPool(SPOTIFY_THREADS);

    @Autowired
    public PlaylistPromptService(SpotifyService spotifyService, GeminiClient geminiClient, ObjectMapper objectMapper,
            @Value("${gemini.playlist-model:" + DEFAULT_MODEL + "}") String model,
            @Value("${gemini.playlist-thinking-level:low}") String thinkingLevel,
            @Value("${gemini.playlist-timeout-seconds:" + DEFAULT_TIMEOUT_SECONDS + "}") int timeoutSeconds) {
        this.spotifyService = spotifyService;
        this.geminiClient = geminiClient;
        this.objectMapper = objectMapper;
        this.geminiOptions = new GeminiClient.Options(model, thinkingLevel, MAX_OUTPUT_TOKENS, timeoutSeconds);
    }

    PlaylistPromptService(SpotifyService spotifyService, GeminiClient geminiClient, ObjectMapper objectMapper) {
        this(spotifyService, geminiClient, objectMapper, DEFAULT_MODEL, "low", DEFAULT_TIMEOUT_SECONDS);
    }

    @PreDestroy
    void shutdown() {
        pool.shutdownNow();
    }

    // ---- suggestions ----

    public Suggestions suggest(String token, SuggestionRequest request) {
        String prompt = request.prompt() == null ? "" : request.prompt().trim();
        if (prompt.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Describe the playlist you want");
        }
        if (prompt.length() > MAX_PROMPT_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The description is too long");
        }
        int count = Math.clamp(request.count(), MIN_COUNT, MAX_COUNT);

        log.info("Playlist suggestions: {} songs for \"{}\" (use taste: {}, familiarity: {})", count,
                oneLine(prompt), request.useTaste(), request.familiarity());
        long start = System.nanoTime();
        ListeningTaste taste = loadTaste(token);
        long tasteDone = System.nanoTime();
        String geminiPrompt = PlaylistPrompt.build(prompt, request, count, request.useTaste() ? taste : null);
        GeminiClient.Answer answer = geminiClient.generate(PlaylistPrompt.SYSTEM_INSTRUCTION, geminiPrompt,
                PlaylistPrompt.RESPONSE_SCHEMA, geminiOptions);
        GeneratedPlaylist generated = parse(answer.json());
        long geminiDone = System.nanoTime();
        List<Track> found = findOnSpotify(token, generated.tracks());
        long searchDone = System.nanoTime();

        List<SuggestedTrack> tracks = pickNew(found, request, taste, count);
        Suggestions.Timings timings = new Suggestions.Timings(ms(start, tasteDone), ms(tasteDone, geminiDone),
                ms(geminiDone, searchDone), ms(start, System.nanoTime()), answer.model(), generated.tracks().size(),
                (int) found.stream().filter(Objects::nonNull).count());
        log.info("Playlist suggestions: taste {} ms, Gemini ({}) {} ms, Spotify search {} ms, total {} ms; "
                + "AI suggested {}, found on Spotify {}, returned {}",
                timings.tasteMs(), timings.model(), timings.geminiMs(), timings.searchMs(), timings.totalMs(),
                timings.suggestedByAi(), timings.foundOnSpotify(), tracks.size());
        if (tracks.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "None of the suggested songs were found on Spotify");
        }
        return new Suggestions(playlistName(generated), details(generated), tracks, timings);
    }

    /** Up to {@code count} found tracks, without duplicates and without what is already in the playlist or was removed. */
    private static List<SuggestedTrack> pickNew(List<Track> found, SuggestionRequest request, ListeningTaste taste,
            int count) {
        Set<String> seen = new HashSet<>();
        TrackHint.valid(request.current()).forEach(h -> seen.add(SongMatcher.songKey(h.name(), h.artist())));
        TrackHint.valid(request.removed()).forEach(h -> seen.add(SongMatcher.songKey(h.name(), h.artist())));

        List<SuggestedTrack> tracks = new ArrayList<>();
        for (Track track : found) {
            if (tracks.size() == count) {
                break;
            }
            if (track != null && track.id() != null && seen.add(SongMatcher.songKey(track)) && seen.add(track.id())) {
                tracks.add(toSuggestion(track, taste.knows(track)));
            }
        }
        return tracks;
    }

    private static SuggestedTrack toSuggestion(Track track, boolean known) {
        return new SuggestedTrack(track.id(), track.uri() != null ? track.uri() : "spotify:track:" + track.id(),
                track.name(), track.artistNames(), track.coverUrl(), track.durationMs(), known);
    }

    private static String playlistName(GeneratedPlaylist generated) {
        return notBlank(generated.name()) ? generated.name().trim() : "My playlist";
    }

    private static List<Detail> details(GeneratedPlaylist generated) {
        return generated.detected() == null ? List.of()
                : generated.detected().stream()
                        .filter(d -> d != null && notBlank(d.label()) && notBlank(d.value()))
                        .map(d -> new Detail(d.label().trim(), d.value().trim()))
                        .limit(PlaylistPrompt.DETAIL_COUNT)
                        .toList();
    }

    private GeneratedPlaylist parse(String json) {
        GeneratedPlaylist playlist = GeminiClient.readAnswer(objectMapper, json, GeneratedPlaylist.class);
        if (playlist.tracks() == null || playlist.tracks().isEmpty()) {
            throw new GeminiException(GeminiException.Reason.FAILED, "Gemini suggested no songs");
        }
        return playlist;
    }

    // ---- saving ----

    /** Creates a private playlist in the user's Spotify account, or updates {@code request.playlistId()}. */
    public SavedPlaylist save(String token, SavePlaylistRequest request) {
        List<String> uris = request.uris() == null ? List.of()
                : request.uris().stream()
                        .filter(uri -> uri != null && uri.startsWith("spotify:track:"))
                        .distinct()
                        .toList();
        if (uris.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The playlist has no tracks");
        }
        if (uris.size() > MAX_SAVED_TRACKS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many tracks");
        }
        String name = notBlank(request.name()) ? truncate(request.name().trim(), 100) : "moodify playlist";
        String description = notBlank(request.prompt())
                ? truncate("Made with moodify from: “" + oneLine(request.prompt()) + "”", 300)
                : "Made with moodify";

        if (notBlank(request.playlistId())) {
            String id = request.playlistId().trim();
            if (!id.matches("[A-Za-z0-9]+")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid playlist id");
            }
            try {
                spotifyService.updatePlaylistDetails(token, id, name, description);
                spotifyService.replacePlaylistItems(token, id, uris);
                return new SavedPlaylist(id, playlistUrl(id));
            } catch (HttpClientErrorException.NotFound e) {
                log.info("Playlist {} no longer exists, creating a new one", id);
            }
        }
        return create(token, name, description, uris);
    }

    private SavedPlaylist create(String token, String name, String description, List<String> uris) {
        Playlist playlist = spotifyService.createPlaylist(token, name, description, false);
        if (playlist == null || playlist.id() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Spotify did not create the playlist");
        }
        try {
            spotifyService.addPlaylistItems(token, playlist.id(), uris);
        } catch (HttpClientErrorException.Unauthorized e) {
            throw e; // session expired: nothing can be cleaned up with this token
        } catch (RuntimeException e) {
            discard(token, playlist.id(), e);
            throw e;
        }
        String url = playlist.externalUrls() != null && playlist.externalUrls().spotify() != null
                ? playlist.externalUrls().spotify()
                : playlistUrl(playlist.id());
        return new SavedPlaylist(playlist.id(), url);
    }

    /** Removes a playlist whose tracks couldn't be added, so no empty playlist stays behind. */
    private void discard(String token, String playlistId, RuntimeException cause) {
        log.warn("Adding tracks to playlist {} failed, removing it", playlistId, cause);
        try {
            spotifyService.removePlaylist(token, playlistId);
        } catch (RuntimeException e) {
            log.warn("Playlist {} could not be removed, the next save will reuse it", playlistId, e);
            throw new PlaylistIncompleteException(playlistId, cause);
        }
    }

    private static String playlistUrl(String id) {
        return "https://open.spotify.com/playlist/" + id;
    }

    // ---- Spotify ----

    /** Top artists and tracks of all time ranges plus recently played, loaded in parallel. */
    private ListeningTaste loadTaste(String token) {
        var artists = async(() -> itemsOf(spotifyService.getTopArtists(token, TimeRange.medium_term, TASTE_ARTISTS, 0)));
        var shortTracks = async(() -> itemsOf(spotifyService.getTopTracks(token, TimeRange.short_term, 50, 0)));
        var mediumTracks = async(() -> itemsOf(spotifyService.getTopTracks(token, TimeRange.medium_term, 50, 0)));
        var longTracks = async(() -> itemsOf(spotifyService.getTopTracks(token, TimeRange.long_term, 50, 0)));
        var recent = async(() -> RecentTracks.tracksOf(spotifyService.getRecentTracks(token, 50, 0, 0)));

        List<Artist> topArtists = join(artists);
        List<Track> medium = join(mediumTracks);
        List<Track> known = new ArrayList<>(medium);
        known.addAll(join(shortTracks));
        known.addAll(join(longTracks));
        known.addAll(join(recent));
        return ListeningTaste.of(topArtists, medium, known);
    }

    /** Looks up all songs in parallel; the result has the same order, null where nothing fitting was found. */
    private List<Track> findOnSpotify(String token, List<GeneratedTrack> songs) {
        List<CompletableFuture<Track>> lookups = songs.stream()
                .filter(s -> s != null && notBlank(s.title()) && notBlank(s.artist()))
                .map(s -> async(() -> find(token, s.title().trim(), s.artist().trim())))
                .toList();
        return lookups.stream().map(PlaylistPromptService::join).toList();
    }

    /** Exact field search first, then a free text search; only accepts results by the right artist. */
    private Track find(String token, String title, String artist) {
        try {
            Track exact = SongMatcher.firstMatch(
                    spotifyService.searchTracks(token, "track:" + title + " artist:" + artist, 3), title, artist);
            return exact != null ? exact
                    : SongMatcher.firstMatch(spotifyService.searchTracks(token, title + " " + artist, 5), title,
                            artist);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401) {
                throw e; // session expired: the whole request fails
            }
            log.warn("Spotify search for \"{} - {}\" failed: {}", title, artist, e.getStatusCode());
            return null;
        }
    }

    private <T> CompletableFuture<T> async(Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, pool);
    }

    /** Waits for the task; its exception is rethrown unwrapped, so UpstreamErrorHandler sees Spotify's status. */
    private static <T> T join(CompletableFuture<T> future) {
        try {
            return future.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw e;
        }
    }

    // ---- helpers ----

    private static long ms(long fromNanos, long toNanos) {
        return (toNanos - fromNanos) / 1_000_000;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String oneLine(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
