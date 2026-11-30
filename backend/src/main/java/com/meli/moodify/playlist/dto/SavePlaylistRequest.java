package com.meli.moodify.playlist.dto;

import java.util.List;

/**
 * @param name   playlist name
 * @param prompt the user's description, used for the playlist description
 * @param uris   Spotify track URIs in playlist order
 * @param playlistId playlist to update; null or blank = create a new one
 */
public record SavePlaylistRequest(String name, String prompt, List<String> uris, String playlistId) {
}
