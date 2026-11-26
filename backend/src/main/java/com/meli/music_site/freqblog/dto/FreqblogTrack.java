package com.meli.music_site.freqblog.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

/**
 * Full response of FreqBlog's GET /lookup endpoint.
 * Wrapper types (Double, Integer, Boolean) are used because many fields can be null.
 * Field names are mapped to/from snake_case, so the frontend receives the same JSON as FreqBlog returns.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record FreqblogTrack(
        // identity
        String trackName,
        String artistName,
        String albumName,
        String itunesTrackId,
        String isrc,
        String mbid,

        // remix info
        Boolean isRemix,
        String remixer,
        String mixName,
        String remixOfIsrc,

        // release
        String releaseDate,
        Long durationMs,
        Boolean explicit,

        // tempo
        Double bpm,
        Double bpmAlt,
        Double bpmConfidence,
        Integer bpmSnapped,

        // key
        String key,
        Double keyConfidence,
        Integer mode,
        Integer keyInt,
        String camelot,
        String openKey,

        // audio features
        Double energy,
        Double loudnessDb,
        Double danceability,
        Double valence,
        Double speechiness,
        Double instrumentalness,
        Double liveness,
        Double acousticness,
        Integer timeSignature,

        // mood / genre
        String mood,
        MoodVector moodVector,
        String genre,
        Extended extended,

        // low-level analysis
        Double onsetRate,
        Double dynamicComplexity,
        Double tuningFrequency,
        Double averageLoudness,

        // meta
        String featureSource,
        String backfillStatus,
        String backfillNotificationId,
        PreviewLoudness previewLoudness,
        Integer chartPeak
) {
}
