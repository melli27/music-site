package com.meli.music_site.profile;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Gemini could not write the profile. {@link #getReason()} tells the frontend why, so it can show
 * a fitting message (sent as {@code {"code": "...", "message": "..."}} by MusicProfileController).
 */
public class GeminiException extends ResponseStatusException {

    public enum Reason {
        /** GEMINI_API_KEY is not set */
        NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE),
        /** Gemini answered 500/503/504 or was unreachable, even after retrying (usually "high demand") */
        OVERLOADED(HttpStatus.SERVICE_UNAVAILABLE),
        /** Gemini answered 429: request quota used up */
        RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
        /** anything else (bad key, invalid request, empty answer) */
        FAILED(HttpStatus.BAD_GATEWAY);

        final HttpStatus status;

        Reason(HttpStatus status) {
            this.status = status;
        }
    }

    private final Reason geminiReason;

    public GeminiException(Reason reason, String message) {
        super(reason.status, message);
        this.geminiReason = reason;
    }

    public Reason getGeminiReason() {
        return geminiReason;
    }

    /** Worth trying again right away: Gemini is only temporarily unavailable. */
    boolean isRetryable() {
        return geminiReason == Reason.OVERLOADED;
    }
}
