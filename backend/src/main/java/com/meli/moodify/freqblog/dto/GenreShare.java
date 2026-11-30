package com.meli.moodify.freqblog.dto;

/**
 * @param name    genre formatted for display, e.g. "UK Hip Hop"
 * @param percent share among the tracks that have a genre
 */
public record GenreShare(String name, int percent) {
}
