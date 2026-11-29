package com.meli.music_site.profile;

import com.meli.music_site.security.AccessTokens;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI-written music profile of the logged-in user. Gemini errors: see
 * {@link com.meli.music_site.gemini.GeminiErrorHandler}.
 */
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
}
