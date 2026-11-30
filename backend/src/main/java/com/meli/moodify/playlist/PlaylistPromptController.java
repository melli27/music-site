package com.meli.moodify.playlist;

import com.meli.moodify.playlist.dto.SavePlaylistRequest;
import com.meli.moodify.playlist.dto.SavedPlaylist;
import com.meli.moodify.playlist.dto.SuggestionRequest;
import com.meli.moodify.playlist.dto.Suggestions;
import com.meli.moodify.security.AccessTokens;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Playlist per prompt. Gemini errors: see {@link com.meli.moodify.gemini.GeminiErrorHandler}. */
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

    @ExceptionHandler(PlaylistIncompleteException.class)
    public ResponseEntity<Map<String, String>> handleIncomplete(PlaylistIncompleteException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                "code", "PLAYLIST_INCOMPLETE",
                "message", e.getMessage(),
                "playlistId", e.getPlaylistId()));
    }

    /** Creates a private playlist in the user's Spotify account, or updates the one saved before. */
    @PostMapping("/playlists")
    public SavedPlaylist save(
            @RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client,
            @RequestBody SavePlaylistRequest request) {
        return service.save(AccessTokens.of(client), request);
    }
}
