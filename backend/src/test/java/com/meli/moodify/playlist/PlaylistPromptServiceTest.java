package com.meli.moodify.playlist;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.moodify.playlist.dto.Familiarity;
import com.meli.moodify.playlist.dto.SavePlaylistRequest;
import com.meli.moodify.playlist.dto.SuggestionRequest;
import com.meli.moodify.playlist.dto.SuggestionRequest.TrackHint;
import com.meli.moodify.playlist.dto.Suggestions;
import com.meli.moodify.gemini.GeminiClient;
import com.meli.moodify.spotify.SpotifyService;
import com.meli.moodify.spotify.TimeRange;
import com.meli.moodify.spotify.dto.Playlist;
import com.meli.moodify.spotify.dto.TopItems;
import com.meli.moodify.spotify.dto.Track;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Playlist suggestions with mocked Spotify and Gemini. */
class PlaylistPromptServiceTest {

        private static final String ANSWER = """
                        {"name": "Saturday Jazz",
                         "detected": [{"label": "Genre", "value": "Jazz"}, {"label": "Tempo", "value": " "}],
                         "tracks": [
                           {"title": "Watermelon Man", "artist": "Herbie Hancock"},
                           {"title": "Made Up Song", "artist": "Nobody"},
                           {"title": "Space 1.8", "artist": "Nala Sinephro"},
                           {"title": "Moanin'", "artist": "Art Blakey & The Jazz Messengers"},
                           {"title": "The Sidewinder", "artist": "Lee Morgan"}
                         ]}""";

        private final ObjectMapper mapper = new ObjectMapper();
        private SpotifyService spotify;
        private GeminiClient gemini;
        private PlaylistPromptService service;

        @BeforeEach
        void setUp() {
                spotify = mock(SpotifyService.class);
                gemini = mock(GeminiClient.class);
                service = new PlaylistPromptService(spotify, gemini, mapper);

                when(spotify.getTopArtists(anyString(), any(), anyInt(), anyInt())).thenReturn(page(List.of()));
                when(spotify.getTopTracks(anyString(), any(), anyInt(), anyInt())).thenReturn(page(List.of()));
                when(spotify.getTopTracks("token", TimeRange.medium_term, 50, 0))
                                .thenReturn(page(List.of(track("t3", "Space 1.8", "Nala Sinephro"))));
                when(spotify.getRecentTracks(anyString(), anyInt(), anyLong(), anyLong())).thenReturn(null);
                when(gemini.generate(anyString(), anyString(), any(),
                                eq(new GeminiClient.Options(PlaylistPromptService.DEFAULT_MODEL, "low",
                                                PlaylistPromptService.MAX_OUTPUT_TOKENS,
                                                PlaylistPromptService.DEFAULT_TIMEOUT_SECONDS))))
                                .thenReturn(new GeminiClient.Answer(ANSWER, "lite-model"));

                when(spotify.searchTracks(eq("token"), anyString(), anyInt())).thenReturn(List.of());
                when(spotify.searchTracks(eq("token"), startsWith("track:Watermelon Man"), anyInt()))
                                .thenReturn(List.of(track("t1", "Watermelon Man - Remastered", "Herbie Hancock")));
                when(spotify.searchTracks(eq("token"), startsWith("track:Space 1.8"), anyInt()))
                                .thenReturn(List.of(track("t3", "Space 1.8", "Nala Sinephro")));
                // karaoke version first: must be skipped
                when(spotify.searchTracks(eq("token"), startsWith("track:Moanin'"), anyInt()))
                                .thenReturn(List.of(track("k1", "Moanin'", "Karaoke Stars"),
                                                track("t4", "Moanin'", "Art Blakey")));
                when(spotify.searchTracks(eq("token"), startsWith("track:The Sidewinder"), anyInt()))
                                .thenReturn(List.of(track("t5", "The Sidewinder", "Lee Morgan")));
        }

        @AfterEach
        void tearDown() {
                service.shutdown();
        }

        @Test
        void suggestsFoundTracksInOrderAndMarksKnownOnes() {
                Suggestions result = service.suggest("token", request(10, List.of(), List.of()));

                assertThat(result.name()).isEqualTo("Saturday Jazz");
                assertThat(result.detected()).extracting(Suggestions.Detail::label).containsExactly("Genre");
                assertThat(result.tracks()).extracting(Suggestions.SuggestedTrack::id).containsExactly("t1", "t3", "t4",
                                "t5");
                assertThat(result.tracks()).extracting(Suggestions.SuggestedTrack::known)
                                .containsExactly(false, true, false, false);
                assertThat(result.tracks().getFirst().uri()).isEqualTo("spotify:track:t1");
        }

        @Test
        void returnsAtMostCountAndSkipsCurrentAndRemovedTracks() {
                Suggestions result = service.suggest("token", request(2,
                                List.of(new TrackHint("Watermelon Man", "Herbie Hancock")),
                                List.of(new TrackHint("Space 1.8", "Nala Sinephro"))));

                assertThat(result.tracks()).extracting(Suggestions.SuggestedTrack::id).containsExactly("t4", "t5");
        }

        @Test
        void sendsTasteAndFamiliarityOnlyWhenWanted() {
                ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);

                service.suggest("token", new SuggestionRequest("Jazz", List.of("more brass"), true, Familiarity.NEW, 4,
                                List.of(), List.of()));
                service.suggest("token", new SuggestionRequest("Jazz", null, false, Familiarity.NEW, 4, null, null));

                verify(gemini, org.mockito.Mockito.times(2)).generate(anyString(), prompt.capture(), any(),
                                any(GeminiClient.Options.class));
                assertThat(prompt.getAllValues().get(0))
                                .contains("\"Jazz\"", "- more brass", "Space 1.8 - Nala Sinephro", "doesn't know yet",
                                                "Suggest 7 songs");
                assertThat(prompt.getAllValues().get(1)).doesNotContain("Top tracks", "doesn't know");
        }

        @Test
        void searchErrorsOnlyDropThatTrackButExpiredSessionFailsTheRequest() {
                when(spotify.searchTracks(eq("token"), startsWith("track:The Sidewinder"), anyInt()))
                                .thenThrow(HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "", HttpHeaders.EMPTY,
                                                new byte[0], null));
                assertThat(service.suggest("token", request(10, List.of(), List.of())).tracks()).hasSize(3);

                when(spotify.searchTracks(eq("token"), startsWith("track:Space"), anyInt()))
                                .thenThrow(HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "", HttpHeaders.EMPTY,
                                                new byte[0], null));
                assertThatThrownBy(() -> service.suggest("token", request(10, List.of(), List.of())))
                                .isInstanceOf(HttpClientErrorException.Unauthorized.class);
        }

        @Test
        void emptyPromptIsRejected() {
                assertThatThrownBy(() -> service.suggest("token",
                                new SuggestionRequest("  ", null, true, null, 10, null, null)))
                                .isInstanceOfSatisfying(ResponseStatusException.class,
                                                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }

        @Test
        void savesAPrivatePlaylistWithTheTracks() throws Exception {
                Playlist created = mapper.readValue("""
                                {"id": "p1", "external_urls": {"spotify": "https://open.spotify.com/playlist/p1"}}""",
                                Playlist.class);
                when(spotify.createPlaylist(eq("token"), eq("Saturday Jazz"), anyString(), eq(false)))
                                .thenReturn(created);

                var saved = service.save("token", new SavePlaylistRequest("Saturday Jazz", "Jazz\nfor Saturday",
                                List.of("spotify:track:t1", "bad", "spotify:track:t3", "spotify:track:t1"), null));

                assertThat(saved.url()).isEqualTo("https://open.spotify.com/playlist/p1");
                verify(spotify).createPlaylist("token", "Saturday Jazz", "Made with moodify from: “Jazz for Saturday”",
                                false);
                verify(spotify).addPlaylistItems("token", "p1", List.of("spotify:track:t1", "spotify:track:t3"));
        }

        @Test
        void savingAgainUpdatesTheSamePlaylist() {
                var saved = service.save("token", save("p1"));

                assertThat(saved.id()).isEqualTo("p1");
                verify(spotify).updatePlaylistDetails("token", "p1", "Jazz", "Made with moodify");
                verify(spotify).replacePlaylistItems("token", "p1", List.of("spotify:track:t1"));
                verify(spotify, never()).createPlaylist(any(), any(), any(), anyBoolean());
        }

        @Test
        void aPlaylistThatNoLongerExistsIsCreatedAgain() throws Exception {
                doThrow(error(HttpStatus.NOT_FOUND)).when(spotify).updatePlaylistDetails(any(), any(), any(), any());
                createsPlaylist("p2");

                assertThat(service.save("token", save("p1")).id()).isEqualTo("p2");
        }

        @Test
        void failedUpdateNeverRemovesThePlaylist() {
                doThrow(error(HttpStatus.TOO_MANY_REQUESTS)).when(spotify).replacePlaylistItems(any(), any(), any());

                assertThatThrownBy(() -> service.save("token", save("p1")))
                                .isInstanceOf(HttpClientErrorException.TooManyRequests.class);
                verify(spotify, never()).removePlaylist(any(), any());
        }

        @Test
        void newPlaylistIsRemovedWhenItsTracksCannotBeAdded() throws Exception {
                createsPlaylist("p1");
                doThrow(error(HttpStatus.TOO_MANY_REQUESTS)).when(spotify).addPlaylistItems(any(), any(), any());

                assertThatThrownBy(() -> service.save("token", save(null)))
                                .isInstanceOf(HttpClientErrorException.TooManyRequests.class);
                verify(spotify).removePlaylist("token", "p1");
        }

        @Test
        void playlistThatCannotBeRemovedIsReportedSoTheNextSaveReusesIt() throws Exception {
                createsPlaylist("p1");
                doThrow(error(HttpStatus.BAD_REQUEST)).when(spotify).addPlaylistItems(any(), any(), any());
                doThrow(error(HttpStatus.FORBIDDEN)).when(spotify).removePlaylist(any(), any());

                assertThatThrownBy(() -> service.save("token", save(null)))
                                .isInstanceOfSatisfying(PlaylistIncompleteException.class,
                                                e -> assertThat(e.getPlaylistId()).isEqualTo("p1"));
        }

        @Test
        void invalidPlaylistIdIsRejected() {
                assertThatThrownBy(() -> service.save("token", save("../me")))
                                .isInstanceOfSatisfying(ResponseStatusException.class,
                                                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }

        private void createsPlaylist(String id) throws Exception {
                when(spotify.createPlaylist(any(), any(), any(), anyBoolean()))
                                .thenReturn(mapper.readValue("{\"id\": \"" + id + "\"}", Playlist.class));
        }

        private static SavePlaylistRequest save(String playlistId) {
                return new SavePlaylistRequest("Jazz", null, List.of("spotify:track:t1"), playlistId);
        }

        private static HttpClientErrorException error(HttpStatus status) {
                return HttpClientErrorException.create(status, "", HttpHeaders.EMPTY, new byte[0], null);
        }

        @Test
        void normalizeIgnoresVersionsAccentsAndPunctuation() {
                assertThat(SongMatcher.normalize("María También (feat. X) - Remastered 2019"))
                                .isEqualTo("maria tambien");
                assertThat(SongMatcher.splitArtists("Art Blakey & The Jazz Messengers"))
                                .containsExactly("art blakey the jazz messengers", "art blakey", "the jazz messengers");
        }

        private static SuggestionRequest request(int count, List<TrackHint> current, List<TrackHint> removed) {
                return new SuggestionRequest("Jazz for Saturday night", List.of(), true, Familiarity.MIX, count,
                                current, removed);
        }

        private Track track(String id, String name, String artist) {
                try {
                        return mapper.readValue("""
                                        {"id": "%s", "name": "%s", "uri": "spotify:track:%s", "duration_ms": 200000,
                                         "artists": [{"name": "%s"}], "album": {"images": []}}""".formatted(id, name,
                                        id, artist), Track.class);
                } catch (Exception e) {
                        throw new IllegalStateException(e);
                }
        }

        private static <T> TopItems<T> page(List<T> items) {
                return new TopItems<>(null, items.size(), null, 0, null, items.size(), items);
        }
}
