package com.meli.music_site.profile;

import com.meli.music_site.config.CorsConfig;
import com.meli.music_site.config.UpstreamErrorHandler;
import com.meli.music_site.gemini.GeminiErrorHandler;
import com.meli.music_site.gemini.GeminiException;
import com.meli.music_site.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Client;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Error responses of the music profile endpoints, as the frontend sees them.
 */
@WebMvcTest(MusicProfileController.class)
@Import({ SecurityConfig.class, CorsConfig.class, UpstreamErrorHandler.class, GeminiErrorHandler.class })
@ActiveProfiles("test")
class MusicProfileControllerTest {

        @Autowired
        private MockMvc mvc;

        @MockitoBean
        private MusicProfileService service;

        @Test
        void overloadedGeminiGives503WithCodeAndRetryAfter() throws Exception {
                when(service.getProfile(any(), any(), anyBoolean()))
                                .thenThrow(new GeminiException(GeminiException.Reason.OVERLOADED,
                                                "Gemini request failed: 503"));

                mvc.perform(post("/music-profile/regenerate").with(oauth2Login()).with(spotifyClient())
                                .with(csrf().asHeader()))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(header().string("Retry-After",
                                                String.valueOf(GeminiErrorHandler.RETRY_AFTER_SECONDS)))
                                .andExpect(jsonPath("$.code").value("OVERLOADED"));
        }

        @Test
        void failedGeminiCallIsBadGatewayNotUnauthorized() throws Exception {
                when(service.getProfile(any(), any(), anyBoolean()))
                                .thenThrow(new GeminiException(GeminiException.Reason.FAILED,
                                                "Gemini request failed: 403"));

                mvc.perform(get("/music-profile").with(oauth2Login()).with(spotifyClient()))
                                .andExpect(status().isBadGateway())
                                .andExpect(header().doesNotExist("Retry-After"))
                                .andExpect(jsonPath("$.code").value("FAILED"));
        }

        private static RequestPostProcessor spotifyClient() {
                return oauth2Client("spotify")
                                .accessToken(new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "token",
                                                Instant.now(), Instant.now().plusSeconds(3600)));
        }
}
