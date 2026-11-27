package com.meli.music_site.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Last generated music profile per Spotify user, so page loads don't call Gemini every time. */
@Entity
@Table(name = "music_profile")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MusicProfileEntry {

    /** Spotify user id */
    @Id
    private String userId;

    /** MusicProfile as JSON */
    @Column(length = 20_000, nullable = false)
    private String profileJson;

    @Column(nullable = false)
    private Instant createdAt;

    MusicProfileEntry(String userId, String profileJson, Instant createdAt) {
        this.userId = userId;
        this.profileJson = profileJson;
        this.createdAt = createdAt;
    }
}
