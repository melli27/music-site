package com.meli.music_site.freqblog.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MoodVector(
        Double happy,
        Double sad,
        Double aggressive,
        Double relaxed,
        Double party
) {
}
