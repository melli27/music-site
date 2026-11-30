package com.meli.moodify.spotify;

import com.meli.moodify.spotify.dto.RecentTracks;
import com.meli.moodify.spotify.dto.TopItems;
import com.meli.moodify.spotify.dto.Track;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(SpotifyService.class)
@ActiveProfiles("test")
class SpotifyServiceTest {

    @Autowired
    private SpotifyService spotifyService;

    @Autowired
    private MockRestServiceServer server;

    @Test
    void topTracksSendsTokenAndMapsSnakeCaseFields() {
        server.expect(requestTo(SpotifyService.BASE_URL + "/me/top/tracks?time_range=medium_term&limit=2&offset=0"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
                .andRespond(withSuccess("""
                        {"limit": 2, "offset": 0, "total": 1, "items": [{
                          "id": "t1", "name": "Song", "duration_ms": 201000, "is_playable": true,
                          "external_ids": {"isrc": "USAT21234567"},
                          "album": {"name": "Album", "release_date": "2024-05-01",
                                    "images": [{"url": "https://img", "width": 64, "height": 64}]},
                          "artists": [{"id": "a1", "name": "Artist"}],
                          "some_new_field": "ignored"
                        }]}
                        """, MediaType.APPLICATION_JSON));

        TopItems<Track> result = spotifyService.getTopTracks("token-1", TimeRange.medium_term, 2, 0);

        Track track = result.items().getFirst();
        assertThat(track.durationMs()).isEqualTo(201000);
        assertThat(track.isPlayable()).isTrue();
        assertThat(track.externalIds().isrc()).isEqualTo("USAT21234567");
        assertThat(track.album().releaseDate()).isEqualTo("2024-05-01");
        assertThat(track.artists().getFirst().name()).isEqualTo("Artist");
        server.verify();
    }

    @Test
    void recentTracksUsesOnlyAfterWhenBothAreSet() {
        server.expect(requestTo(SpotifyService.BASE_URL + "/me/player/recently-played?limit=10&after=100"))
                .andRespond(withSuccess("""
                        {"limit": 10, "items": [{"played_at": "2026-11-26T10:00:00Z", "track": {"id": "t1"}}]}
                        """, MediaType.APPLICATION_JSON));

        RecentTracks result = spotifyService.getRecentTracks("token", 10, 100, 200);

        assertThat(result.items().getFirst().playedAt()).isEqualTo("2026-11-26T10:00:00Z");
        server.verify();
    }

    @Test
    void replacingMoreThan100ItemsOverwritesTheFirst100AndAppendsTheRest() {
        List<String> uris = IntStream.range(0, 150).mapToObj(i -> "spotify:track:" + i).toList();
        String url = SpotifyService.BASE_URL + "/playlists/p1/items";
        server.expect(requestTo(url)).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.uris.length()").value(100))
                .andRespond(withSuccess());
        server.expect(requestTo(url)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.uris.length()").value(50))
                .andExpect(jsonPath("$.uris[0]").value("spotify:track:100"))
                .andRespond(withSuccess());

        spotifyService.replacePlaylistItems("token", "p1", uris);
        server.verify();
    }

    @Test
    void updatesDetailsAndRemovesPlaylists() {
        server.expect(requestTo(SpotifyService.BASE_URL + "/playlists/p1")).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.name").value("New name"))
                .andRespond(withSuccess());
        server.expect(requestTo(SpotifyService.BASE_URL + "/me/library?uris=spotify%3Aplaylist%3Ap1"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        spotifyService.updatePlaylistDetails("token", "p1", "New name", "Description");
        spotifyService.removePlaylist("token", "p1");
        server.verify();
    }

    @Test
    void spotifyErrorsAreThrownWithTheirStatus() {
        server.expect(requestTo(SpotifyService.BASE_URL + "/me"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> spotifyService.getUser("token"))
                .isInstanceOfSatisfying(HttpClientErrorException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }
}
