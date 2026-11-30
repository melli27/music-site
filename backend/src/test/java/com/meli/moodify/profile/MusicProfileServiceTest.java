package com.meli.moodify.profile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.moodify.gemini.GeminiClient;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.meli.moodify.freqblog.FreqblogService;
import com.meli.moodify.freqblog.dto.BulkLookupResponse;
import com.meli.moodify.spotify.SpotifyService;
import com.meli.moodify.spotify.dto.Album;
import com.meli.moodify.spotify.dto.Artist;
import com.meli.moodify.spotify.dto.Image;
import com.meli.moodify.spotify.dto.TopItems;
import com.meli.moodify.spotify.dto.Track;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Profile generation with mocked Spotify / FreqBlog / Gemini and the real
 * (in-memory) profile table.
 */
@DataJpaTest
@ActiveProfiles("test")
class MusicProfileServiceTest {

        private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");
        private static final String ANSWER = """
                        {"title": "The Genre-Hopping Daydreamer",
                         "paragraphs": ["First paragraph.", "Second paragraph.", "Third paragraph.", "Fourth one is dropped."],
                         "tags": ["Atmospheric", "Genre Hopper", " ", "Loyal Listener", "Curious", "Too many"]}""";

        @Autowired
        private MusicProfileRepository repository;

        private SpotifyService spotify;
        private FreqblogService freqblog;
        private GeminiClient gemini;
        private MusicProfileService service;

        @BeforeEach
        void setUp() {
                spotify = mock(SpotifyService.class);
                freqblog = mock(FreqblogService.class);
                gemini = mock(GeminiClient.class);
                ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
                service = new MusicProfileService(spotify, freqblog, gemini, repository, mapper,
                                Clock.fixed(NOW, ZoneOffset.UTC));

                List<Artist> artists = List.of(
                                artist("Khruangbin", 60, "psychedelic soul", "neo-soul"),
                                artist("Nala Sinephro", 40, "spiritual jazz"),
                                artist("Little Simz", 70, "uk hip hop", "neo-soul"),
                                artist("Rosalía", 85, "flamenco pop"),
                                artist("Fifth", 30));
                when(spotify.getTopArtists(eq("token"), eq(MusicProfileService.TIME_RANGE), anyInt(), eq(0)))
                                .thenReturn(page(artists));
                when(spotify.getTopTracks(eq("token"), eq(MusicProfileService.TIME_RANGE), anyInt(), eq(0)))
                                .thenReturn(page(List.of(track("María También", "Khruangbin", "2018-01-26"))));
                when(freqblog.bulkLookup(any())).thenThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS));
                when(gemini.generate(anyString(), anyString(), any(), any())).thenReturn(answer(ANSWER));
        }

        @Test
        void generatesProfileFromListeningData() {
                MusicProfile profile = service.getProfile("token", "user1", false);

                assertThat(profile.title()).isEqualTo("The Genre-Hopping Daydreamer");
                assertThat(profile.paragraphs()).containsExactly("First paragraph.", "Second paragraph.", "Third paragraph.");
                assertThat(profile.tags()).containsExactly("Atmospheric", "Genre Hopper", "Loyal Listener", "Curious");
                assertThat(profile.topArtists()).extracting(MusicProfile.ArtistRef::name)
                                .containsExactly("Khruangbin", "Nala Sinephro", "Little Simz", "Rosalía");
                assertThat(profile.artistCount()).isEqualTo(5);
                assertThat(profile.topGenres()).isEmpty(); // FreqBlog is down: artist genres are no substitute
                assertThat(profile.signatureTrack().name()).isEqualTo("María También");
                assertThat(profile.signatureTrack().imageUrl()).isEqualTo("https://img/300");
                assertThat(profile.createdAt()).isEqualTo(NOW);

                ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
                verify(gemini).generate(anyString(), prompt.capture(), any(), any());
                assertThat(prompt.getValue())
                                .contains("1. Khruangbin (psychedelic soul, neo-soul)")
                                .contains("1. María También - Khruangbin (2018)")
                                .doesNotContain("Most common genres");
        }

        @Test
        void savedProfileIsReusedUntilRegenerated() {
                service.getProfile("token", "user1", false);
                MusicProfile cached = service.getProfile("token", "user1", false);
                service.getProfile("token", "user1", true);

                verify(gemini, times(2)).generate(anyString(), anyString(), any(), any());
                assertThat(cached.title()).isEqualTo("The Genre-Hopping Daydreamer");
                assertThat(cached.createdAt()).isEqualTo(NOW);
                assertThat(repository.count()).isEqualTo(1);
        }

        @Test
        void noListeningDataGives422WithoutCallingGemini() {
                when(spotify.getTopArtists(any(), any(), anyInt(), anyInt())).thenReturn(page(List.of()));
                when(spotify.getTopTracks(any(), any(), anyInt(), anyInt())).thenReturn(page(List.of()));

                assertThatThrownBy(() -> service.getProfile("token", "user1", false))
                                .isInstanceOfSatisfying(ResponseStatusException.class,
                                                e -> assertThat(e.getStatusCode())
                                                                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
                verify(gemini, times(0)).generate(anyString(), anyString(), any(), any());
        }

        @Test
        void invalidGeminiAnswerIsBadGateway() {
                when(gemini.generate(anyString(), anyString(), any(), any())).thenReturn(answer("not json"));

                assertThatThrownBy(() -> service.getProfile("token", "user1", false))
                                .isInstanceOfSatisfying(ResponseStatusException.class,
                                                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
                assertThat(repository.count()).isZero();
        }

        @Test
        void genresComeFromTheTracksNotFromTheArtists() throws Exception {
                BulkLookupResponse lookup = new ObjectMapper().readValue("""
                                {"results": [{"found": true, "result": {"genre": "dream pop"}}]}""",
                                BulkLookupResponse.class);
                doReturn(lookup).when(freqblog).bulkLookup(any());

                assertThat(service.getProfile("token", "user1", false).topGenres()).containsExactly("Dream Pop");
        }

        private static Artist artist(String name, int popularity, String... genres) {
                return new Artist(null, null, List.of(genres), null, name,
                                List.of(new Image("https://img/" + name, 160, 160)),
                                name, popularity, "artist", null);
        }

        private static Track track(String name, String artist, String releaseDate) {
                Album album = new Album(null, null, null, null, null,
                                List.of(new Image("https://img/640", 640, 640), new Image("https://img/300", 300, 300),
                                                new Image("https://img/64", 64, 64)),
                                null, releaseDate, "day", 10, "album", null);
                return new Track(album, List.of(artist(artist, 50)), 1, 200000, false, null, null, null, name, true,
                                name,
                                50, null, 1, "track", null, false);
        }

        private static GeminiClient.Answer answer(String json) {
                return new GeminiClient.Answer(json, "test-model");
        }

        private static <T> TopItems<T> page(List<T> items) {
                return new TopItems<>(null, items.size(), null, 0, null, items.size(), items);
        }
}
