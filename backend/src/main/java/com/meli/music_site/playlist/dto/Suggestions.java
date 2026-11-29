package com.meli.music_site.playlist.dto;

import java.util.List;

/**
 * Suggested playlist.
 *
 * @param name     playlist name proposed by Gemini
 * @param detected what Gemini understood from the prompt, e.g. Genre: Jazz, Tempo: about 130 BPM
 * @param tracks   tracks found on Spotify, in playlist order
 */
public record Suggestions(String name, List<Detail> detected, List<SuggestedTrack> tracks, Timings timings) {

    /**
     * How long each step took, logged in the browser console for debugging.
     *
     * @param tasteMs        loading top tracks / artists / recently played from Spotify
     * @param geminiMs       Gemini call including retries while it is overloaded
     * @param searchMs       looking up all suggested songs on Spotify
     * @param totalMs        whole request
     * @param model          Gemini model that answered (a fallback model when the first one was busy)
     * @param suggestedByAi  songs Gemini suggested
     * @param foundOnSpotify songs found on Spotify by the right artist
     */
    public record Timings(long tasteMs, long geminiMs, long searchMs, long totalMs, String model,
                          int suggestedByAi, int foundOnSpotify) {
    }

    public record Detail(String label, String value) {
    }

    /**
     * @param known the user already listens to this song (top tracks or recently played)
     */
    public record SuggestedTrack(String id, String uri, String name, String artist, String imageUrl,
                                 Integer durationMs, boolean known) {
    }
}
