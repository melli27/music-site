package com.meli.music_site.playlist.dto;

/**
 * Playlist created in the user's Spotify account.
 *
 * @param url link to the playlist in Spotify
 */
public record SavedPlaylist(String id, String url) {
}
