package com.meli.music_site;

import com.meli.music_site.auth.AuthController;
import com.meli.music_site.config.CorsConfig;
import com.meli.music_site.config.UpstreamErrorHandler;
import com.meli.music_site.freqblog.FreqblogController;
import com.meli.music_site.freqblog.FreqblogService;
import com.meli.music_site.freqblog.dto.BulkLookupResponse;
import com.meli.music_site.security.SecurityConfig;
import com.meli.music_site.spotify.SpotifyController;
import com.meli.music_site.spotify.SpotifyService;
import com.meli.music_site.spotify.StatsController;
import com.meli.music_site.spotify.TimeRange;
import com.meli.music_site.spotify.dto.ExternalIds;
import com.meli.music_site.spotify.dto.TopItems;
import com.meli.music_site.spotify.dto.Track;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpClientErrorException;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Client;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Controllers together with the real security setup (401, CSRF, logout, error forwarding). */
@WebMvcTest({AuthController.class, StatsController.class, SpotifyController.class, FreqblogController.class})
@Import({SecurityConfig.class, CorsConfig.class, UpstreamErrorHandler.class})
@ActiveProfiles("test")
class WebLayerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SpotifyService spotifyService;

    @MockitoBean
    private FreqblogService freqblogService;

    @Test
    void apiCallWithoutSessionGets401InsteadOfRedirect() throws Exception {
        mvc.perform(get("/stats/top-tracks").param("timeRange", "short_term"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authEndpointIsPublic() throws Exception {
        mvc.perform(get("/auth"))
                .andExpect(status().isOk());
    }

    @Test
    void topTracksAreReturnedInSpotifysSnakeCaseFormat() throws Exception {
        Track track = new Track(null, List.of(), 1, 201000, false, new ExternalIds("ISRC1", null, null),
                null, null, "t1", true, "Song", 50, null, 1, "track", "spotify:track:t1", false);
        when(spotifyService.getTopTracks(eq("token"), eq(TimeRange.short_term), eq(5), eq(0)))
                .thenReturn(new TopItems<>(null, 5, null, 0, null, 1, List.of(track)));

        mvc.perform(get("/stats/top-tracks").param("timeRange", "short_term").param("limit", "5")
                        .with(oauth2Login()).with(spotifyClient()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].duration_ms").value(201000))
                .andExpect(jsonPath("$.items[0].is_playable").value(true))
                .andExpect(jsonPath("$.items[0].external_ids.isrc").value("ISRC1"));
    }

    @Test
    void limitOutsideSpotifysRangeIsRejected() throws Exception {
        mvc.perform(get("/stats/top-artists").param("timeRange", "short_term").param("limit", "51")
                        .with(oauth2Login()).with(spotifyClient()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(spotifyService);
    }

    @Test
    void spotifyErrorStatusIsForwarded() throws Exception {
        when(spotifyService.getTopArtists(any(), any(), anyInt(), anyInt()))
                .thenThrow(HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", new HttpHeaders(),
                        "{\"error\":{\"status\":429}}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        mvc.perform(get("/stats/top-artists").param("timeRange", "short_term")
                        .with(oauth2Login()).with(spotifyClient()))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.status").value(429));
    }

    @Test
    void postWithoutCsrfTokenIsForbidden() throws Exception {
        mvc.perform(post("/freqblog/bulk").with(oauth2Login())
                        .contentType(MediaType.APPLICATION_JSON).content("[{\"track\":\"Song\"}]"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(freqblogService);
    }

    @Test
    void postWithCsrfTokenWorks() throws Exception {
        when(freqblogService.bulkLookup(any())).thenReturn(new BulkLookupResponse(List.of(), 0, 0, 0, 0, null));

        mvc.perform(post("/freqblog/bulk").with(oauth2Login()).with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content("[{\"track\":\"Song\"}]"))
                .andExpect(status().isOk());
    }

    @Test
    void bulkRejectsItemsWithoutQuery() throws Exception {
        mvc.perform(post("/freqblog/bulk").with(oauth2Login()).with(csrf().asHeader())
                        .contentType(MediaType.APPLICATION_JSON).content("[{\"artist\":\"Only artist\"}]"))
                .andExpect(status().isBadRequest());
    }

    // Fresh context: csrf() in other tests swaps the token repository of the shared CsrfFilter
    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.BEFORE_METHOD)
    void csrfCookieIsReadableByTheFrontend() throws Exception {
        mvc.perform(get("/auth"))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().path("XSRF-TOKEN", "/"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false));
    }

    @Test
    void logoutRedirectsToFrontend() throws Exception {
        mvc.perform(post("/logout").with(oauth2Login()).with(csrf()))
                .andExpect(redirectedUrl("http://127.0.0.1:4200"));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor spotifyClient() {
        return oauth2Client("spotify").accessToken(new org.springframework.security.oauth2.core.OAuth2AccessToken(
                org.springframework.security.oauth2.core.OAuth2AccessToken.TokenType.BEARER, "token",
                java.time.Instant.now(), java.time.Instant.now().plusSeconds(3600)));
    }
}
