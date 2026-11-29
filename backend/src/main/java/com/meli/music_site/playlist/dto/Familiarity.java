package com.meli.music_site.playlist.dto;

/** How many songs the listener already knows should be in the playlist. */
public enum Familiarity {
    /** mostly songs from the top tracks and top artists */
    KNOWN,
    /** about half known, half new */
    MIX,
    /** discoveries only */
    NEW
}
