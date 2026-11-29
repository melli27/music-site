package com.meli.music_site.playlist.dto;

import java.util.List;

/**
 * @param name   playlist name
 * @param prompt the user's description, used for the playlist description
 * @param uris   Spotify track URIs in playlist order
 */
public record SavePlaylistRequest(String name, String prompt, List<String> uris) {
}
