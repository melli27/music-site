package com.meli.music_site.profile;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * Minimal client for Gemini's generateContent endpoint with structured (JSON)
 * output.
 * The API key stays in the backend; the browser never sees it.
 */
@Service
public class GeminiClient {

    static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    /** Total tries per profile when Gemini is overloaded (503 "high demand" etc.). */
    static final int MAX_ATTEMPTS = 3;
    /** Wait before the 2nd try; doubled for every further try (plus up to 50 % jitter). */
    static final long FIRST_BACKOFF_MS = 1500;

    /** Pause between tries; replaceable so tests don't actually wait. */
    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final RestClient restClient;
    private final String model;
    private final boolean configured;
    private final Sleeper sleeper;

    @Autowired
    public GeminiClient(RestClient.Builder builder,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.8-flash}") String model) {
        this(builder, apiKey, model, Thread::sleep);
    }

    GeminiClient(RestClient.Builder builder, String apiKey, String model, Sleeper sleeper) {
        this.model = model;
        this.configured = apiKey != null && !apiKey.isBlank();
        this.sleeper = sleeper;
        this.restClient = builder
                .baseUrl(BASE_URL)
                .defaultHeader("x-goog-api-key", apiKey)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    int status = response.getStatusCode().value();
                    log.warn("Gemini returned {}: {}", status, body);
                    // Never forward Gemini's 401/403 (bad key): the frontend would treat it as "session expired".
                    GeminiException.Reason reason = switch (status) {
                        case 429 -> GeminiException.Reason.RATE_LIMITED;
                        case 500, 503, 504 -> GeminiException.Reason.OVERLOADED;
                        default -> GeminiException.Reason.FAILED;
                    };
                    throw new GeminiException(reason, "Gemini request failed: " + status);
                })
                .build();
    }

    /**
     * Sends one prompt and returns the model's answer, which is JSON matching
     * {@code responseSchema}
     * (OpenAPI-style schema as described in Gemini's structured output docs).
     * Retries up to {@link #MAX_ATTEMPTS} times with growing pauses while Gemini is overloaded.
     */
    public String generateJson(String systemInstruction, String prompt, Map<String, Object> responseSchema) {
        if (!configured) {
            throw new GeminiException(GeminiException.Reason.NOT_CONFIGURED, "GEMINI_API_KEY is not set");
        }
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "responseSchema", responseSchema));

        for (int attempt = 1; ; attempt++) {
            try {
                return send(body);
            } catch (GeminiException e) {
                if (!e.isRetryable() || attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                pauseBeforeRetry(attempt);
            } catch (ResourceAccessException e) { // timeout, connection reset...
                log.warn("Gemini unreachable (attempt {}/{}): {}", attempt, MAX_ATTEMPTS, e.getMessage());
                if (attempt >= MAX_ATTEMPTS) {
                    throw new GeminiException(GeminiException.Reason.OVERLOADED, "Gemini unreachable");
                }
                pauseBeforeRetry(attempt);
            }
        }
    }

    private void pauseBeforeRetry(int attempt) {
        long backoff = FIRST_BACKOFF_MS << (attempt - 1);
        long millis = backoff + ThreadLocalRandom.current().nextLong(backoff / 2 + 1);
        log.info("Gemini busy, retrying in {} ms (attempt {}/{})", millis, attempt + 1, MAX_ATTEMPTS);
        try {
            sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GeminiException(GeminiException.Reason.OVERLOADED, "Interrupted while waiting for Gemini");
        }
    }

    private String send(Map<String, Object> body) {
        GenerateResponse response = restClient.post()
                .uri("/models/{model}:generateContent", model)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(GenerateResponse.class);

        String text = response == null || response.candidates() == null ? ""
                : response.candidates().stream()
                        .findFirst()
                        .map(Candidate::content)
                        .filter(content -> content.parts() != null)
                        .map(content -> content.parts().stream()
                                .filter(part -> !Boolean.TRUE.equals(part.thought()))
                                .map(Part::text)
                                .filter(Objects::nonNull)
                                .collect(Collectors.joining()))
                        .orElse("");
        if (text.isBlank()) {
            throw new GeminiException(GeminiException.Reason.FAILED, "Empty response from Gemini");
        }
        return stripCodeFence(text.trim());
    }

    /** Models occasionally wrap JSON in ```json ... ``` even in JSON mode. */
    static String stripCodeFence(String text) {
        if (text.startsWith("```")) {
            int start = text.indexOf('\n');
            int end = text.lastIndexOf("```");
            if (start >= 0 && end > start) {
                return text.substring(start + 1, end).trim();
            }
        }
        return text;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GenerateResponse(List<Candidate> candidates) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Candidate(Content content, String finishReason) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Content(List<Part> parts) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Part(String text, Boolean thought) {
    }
}
