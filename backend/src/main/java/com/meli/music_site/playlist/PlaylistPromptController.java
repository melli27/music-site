package com.meli.music_site.playlist;

import com.meli.music_site.playlist.dto.SavePlaylistRequest;
import com.meli.music_site.playlist.dto.SavedPlaylist;
import com.meli.music_site.playlist.dto.SuggestionRequest;
import com.meli.music_site.playlist.dto.Suggestions;
import com.meli.music_site.security.AccessTokens;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Playlist per prompt. Gemini errors: see {@link com.meli.music_site.gemini.GeminiErrorHandler}. */
@RestController
@RequestMapping("/playlist-prompt")
public class PlaylistPromptController {

    private final PlaylistPromptService service;

    public PlaylistPromptController(PlaylistPromptService service) {
        this.service = service;
    }

    /**
     * Suggests tracks for a description (new playlist, refinement or more tracks).
     * One Gemini call.
     */
    @PostMapping("/suggestions")
    public Suggestions suggest(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client,
            @RequestBody SuggestionRequest request) {
        return service.suggest(AccessTokens.of(client), request);
    }

    /** Creates the playlist as a private playlist in the user's Spotify account. */
    @PostMapping("/playlists")
    public SavedPlaylist save(
            @RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client,
            @RequestBody SavePlaylistRequest request) {
        return service.save(AccessTokens.of(client), request);
    }
}
