package com.meli.music_site.freqblog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Cached FreqBlog result for one track (allowed by FreqBlog's terms), so repeated page loads
 * and backend restarts don't use up the monthly request quota.
 * Either {@code trackJson} is set (found), or {@code retryAt} (FreqBlog marked the track as
 * permanently unavailable; don't ask again before that time).
 */
@Entity
@Table(name = "freqblog_cache")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FreqblogCacheEntry {

    static final int MAX_KEY_LENGTH = 255;

    @Id
    @Column(length = MAX_KEY_LENGTH)
    private String cacheKey;

    /** FreqblogTrack as JSON; null for unavailable tracks. */
    @Column(length = 20_000)
    private String trackJson;

    private Instant retryAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private FreqblogCacheEntry(String cacheKey, String trackJson, Instant retryAt, Instant updatedAt) {
        this.cacheKey = cacheKey;
        this.trackJson = trackJson;
        this.retryAt = retryAt;
        this.updatedAt = updatedAt;
    }

    static FreqblogCacheEntry found(String cacheKey, String trackJson, Instant now) {
        return new FreqblogCacheEntry(cacheKey, trackJson, null, now);
    }

    static FreqblogCacheEntry unavailable(String cacheKey, Instant retryAt, Instant now) {
        return new FreqblogCacheEntry(cacheKey, null, retryAt, now);
    }

    boolean isUnavailableAt(Instant now) {
        return trackJson == null && retryAt != null && now.isBefore(retryAt);
    }
}
