package com.meli.music_site.gemini;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Gemini errors of all endpoints (music profile, playlist per prompt) as
 * {"code": "OVERLOADED", "message": "..."}, so the frontend can explain what
 * went wrong.
 */
@RestControllerAdvice
public class GeminiErrorHandler {

    public static final int RETRY_AFTER_SECONDS = 60;

    @ExceptionHandler(GeminiException.class)
    public ResponseEntity<Map<String, String>> handleGeminiError(GeminiException e) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(e.getStatusCode());
        if (e.getGeminiReason() == GeminiException.Reason.OVERLOADED
                || e.getGeminiReason() == GeminiException.Reason.RATE_LIMITED) {
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(RETRY_AFTER_SECONDS));
        }
        return response.body(Map.of(
                "code", e.getGeminiReason().name(),
                "message", e.getReason() == null ? "" : e.getReason()));
    }
}
