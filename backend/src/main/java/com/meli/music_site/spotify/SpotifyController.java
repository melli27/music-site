package com.meli.music_site.spotify;

import com.meli.music_site.security.AccessTokens;
import com.meli.music_site.spotify.dto.Playlist;
import com.meli.music_site.spotify.dto.SpotifyUser;
import com.meli.music_site.spotify.dto.TopItems;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** User profile and playlists of the logged-in Spotify user. */
@RestController
public class SpotifyController {

    private final SpotifyService spotifyService;

    public SpotifyController(SpotifyService spotifyService) {
        this.spotifyService = spotifyService;
    }

    @GetMapping("/user-profile")
    public SpotifyUser getUserProfile(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client) {
        return spotifyService.getUser(AccessTokens.of(client));
    }

    @GetMapping("/playlists")
    public TopItems<Playlist> getUserPlaylists(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit,
                                               @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return spotifyService.getPlaylists(AccessTokens.of(client), limit, offset);
    }
}
