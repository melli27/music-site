package com.meli.music_site.profile;

import com.meli.music_site.security.AccessTokens;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** AI-written music profile of the logged-in user. */
@RestController
@RequestMapping("/music-profile")
public class MusicProfileController {

    private final MusicProfileService musicProfileService;

    public MusicProfileController(MusicProfileService musicProfileService) {
        this.musicProfileService = musicProfileService;
    }

    /** The saved profile, or a newly generated one if there is none yet. */
    @GetMapping
    public MusicProfile get(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client) {
        return musicProfileService.getProfile(AccessTokens.of(client), client.getPrincipalName(), false);
    }

    /** Writes a new profile from the current listening data (one Gemini call). */
    @PostMapping("/regenerate")
    public MusicProfile regenerate(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client) {
        return musicProfileService.getProfile(AccessTokens.of(client), client.getPrincipalName(), true);
    }

    /** {"code": "OVERLOADED", "message": "..."}, so the frontend can explain what went wrong. */
    @ExceptionHandler(GeminiException.class)
    public ResponseEntity<Map<String, String>> handleGeminiError(GeminiException e) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(e.getStatusCode());
        if (e.getGeminiReason() == GeminiException.Reason.OVERLOADED
                || e.getGeminiReason() == GeminiException.Reason.RATE_LIMITED) {
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(RETRY_AFTER_SECONDS));
        }
        return response.body(Map.of(
                "code", e.getGeminiReason().name(),
                "message", e.getReason() == null ? "" : e.getReason()));
    }

    static final int RETRY_AFTER_SECONDS = 60;
}
