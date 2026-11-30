package com.meli.moodify.playlist;

/**
 * A playlist was created, but its tracks couldn't be added and it couldn't be removed again.
 * The frontend gets its id, so the next try fills this playlist instead of creating another one.
 */
public class PlaylistIncompleteException extends RuntimeException {

    private final String playlistId;

    PlaylistIncompleteException(String playlistId, Throwable cause) {
        super("The playlist was created, but the tracks could not be added", cause);
        this.playlistId = playlistId;
    }

    public String getPlaylistId() {
        return playlistId;
    }
}
