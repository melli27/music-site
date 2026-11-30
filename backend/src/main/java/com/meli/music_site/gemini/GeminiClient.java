package com.meli.music_site.gemini;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/**
 * Minimal client for Gemini's generateContent endpoint with structured (JSON)
 * output.
 * The API key stays in the backend; the browser never sees it.
 * <p>
 * Gemini models are often overloaded ("high demand", 503). With fallback models
 * configured, a busy,
 * rate-limited or too slow model is skipped right away and the next one in the
 * chain is asked.
 */
@Service
public class GeminiClient {

    static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    /** Tries on the same model when no fallback models are configured. */
    static final int MAX_ATTEMPTS = 3;
    /**
     * Wait before the 2nd try; doubled for every further try (plus up to 50 %
     * jitter).
     */
    static final long FIRST_BACKOFF_MS = 1500;
    /**
     * Default read timeout per attempt: a stuck request must not block the page for
     * minutes.
     */
    static final int DEFAULT_TIMEOUT_SECONDS = 90;
    /** Model when {@link Options#model()} is empty; each feature normally sets its own. */
    static final String DEFAULT_MODEL = "gemini-3.6-flash";

    /** Pause between tries; replaceable so tests don't actually wait. */
    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    /** RestClient per read timeout in seconds (null = default timeout). */
    private final IntFunction<RestClient> clientForTimeout;
    private final RestClient defaultClient;
    private final String model;
    /** Asked in this order when the requested model is busy */
    private final List<String> fallbackModels;
    private final boolean configured;
    private final Sleeper sleeper;

    /**
     * Model and timeout are chosen per feature via {@link Options} ({@code gemini.music-profile-*},
     * {@code gemini.playlist-*}); only the API key and the fallback chain are shared.
     */
    @Autowired
    public GeminiClient(RestClient.Builder builder,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.fallback-models:gemini-3.6-flash,gemini-3.5-flash-lite}") List<String> fallbackModels) {
        this.model = DEFAULT_MODEL;
        this.fallbackModels = clean(fallbackModels);
        this.configured = isSet(apiKey);
        this.sleeper = Thread::sleep;
        Map<Integer, RestClient> clients = new ConcurrentHashMap<>();
        this.clientForTimeout = seconds -> clients.computeIfAbsent(seconds,
                s -> configure(builder.clone().requestFactory(requestFactory(s)), apiKey));
        this.defaultClient = clientForTimeout.apply(DEFAULT_TIMEOUT_SECONDS);
    }

    /** For tests: one client (bound to a mock server), timeouts are not applied. */
    GeminiClient(RestClient.Builder builder, String apiKey, String model, List<String> fallbackModels,
            Sleeper sleeper) {
        this.model = model;
        this.fallbackModels = clean(fallbackModels);
        this.configured = isSet(apiKey);
        this.sleeper = sleeper;
        this.defaultClient = configure(builder, apiKey);
        this.clientForTimeout = seconds -> defaultClient;
    }

    private static SimpleClientHttpRequestFactory requestFactory(int timeoutSeconds) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return factory;
    }

    private static RestClient configure(RestClient.Builder builder, String apiKey) {
        return builder
                .baseUrl(BASE_URL)
                .defaultHeader("x-goog-api-key", apiKey)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    int status = response.getStatusCode().value();
                    log.warn("Gemini returned {}: {}", status, body);
                    // Never forward Gemini's 401/403 (bad key): the frontend would treat it as
                    // "session expired".
                    GeminiException.Reason reason = switch (status) {
                        case 429 -> GeminiException.Reason.RATE_LIMITED;
                        case 500, 503, 504 -> GeminiException.Reason.OVERLOADED;
                        default -> GeminiException.Reason.FAILED;
                    };
                    throw new GeminiException(reason, "Gemini request failed: " + status, status);
                })
                .build();
    }

    /**
     * @param model           model id; null or blank = {@link #DEFAULT_MODEL}
     * @param thinkingLevel   "low", "medium", "high"; null or blank = the model's
     *                        default. Gemini 3 models
     *                        think on "high" by default, which can take minutes.
     * @param maxOutputTokens cap for the answer (null = model default, up to ~65k).
     *                        Structured output
     *                        sometimes loops until the limit; a small cap makes
     *                        that fail fast.
     * @param timeoutSeconds  read timeout per model (null =
     *                        {@link #DEFAULT_TIMEOUT_SECONDS}); with fallback
     *                        models, a model that takes longer is skipped
     */
    public record Options(String model, String thinkingLevel, Integer maxOutputTokens, Integer timeoutSeconds) {
        public static final Options DEFAULT = new Options(null, null, null, null);

        boolean hasThinking() {
            return isSet(thinkingLevel);
        }

        Options withoutThinking() {
            return new Options(model, null, maxOutputTokens, timeoutSeconds);
        }
    }

    /** The JSON answer and the model that wrote it (may be a fallback model). */
    public record Answer(String json, String model) {
    }

    /**
     * Sends one prompt and returns the model's answer, which is JSON matching
     * {@code responseSchema}
     * (OpenAPI-style schema as described in Gemini's structured output docs).
     */
    public String generateJson(String systemInstruction, String prompt, Map<String, Object> responseSchema) {
        return generate(systemInstruction, prompt, responseSchema, Options.DEFAULT).json();
    }

    /**
     * Like {@link #generateJson}, with options, and also tells which model
     * answered. If a model doesn't
     * support the thinking level (400), the request is sent again without it.
     */
    public Answer generate(String systemInstruction, String prompt, Map<String, Object> responseSchema,
            Options options) {
        if (!configured) {
            throw new GeminiException(GeminiException.Reason.NOT_CONFIGURED, "GEMINI_API_KEY is not set");
        }
        try {
            return send(body(systemInstruction, prompt, responseSchema, options), options);
        } catch (GeminiException e) {
            if (!options.hasThinking() || e.getUpstreamStatus() != 400) {
                throw e;
            }
            log.warn("Gemini rejected thinkingLevel \"{}\", sending without it", options.thinkingLevel());
            Options without = options.withoutThinking();
            return send(body(systemInstruction, prompt, responseSchema, without), without);
        }
    }

    private static Map<String, Object> body(String systemInstruction, String prompt,
            Map<String, Object> responseSchema, Options options) {
        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("responseSchema", responseSchema);
        if (options.hasThinking()) {
            generationConfig.put("thinkingConfig", Map.of("thinkingLevel", options.thinkingLevel()));
        }
        if (options.maxOutputTokens() != null) {
            generationConfig.put("maxOutputTokens", options.maxOutputTokens());
        }
        return Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
                "generationConfig", generationConfig);
    }

    private Answer send(Map<String, Object> body, Options options) {
        RestClient client = options.timeoutSeconds() == null ? defaultClient
                : clientForTimeout.apply(options.timeoutSeconds());
        String requested = isSet(options.model()) ? options.model().trim() : model;
        Set<String> chain = new LinkedHashSet<>();
        chain.add(requested);
        chain.addAll(fallbackModels);
        String thinking = thinkingLabel(options);
        log.info("Gemini request: models {} (in this order), thinking level {}, max output tokens {}, timeout {} s",
                chain, thinking, options.maxOutputTokens() == null ? "model default" : options.maxOutputTokens(),
                options.timeoutSeconds() == null ? DEFAULT_TIMEOUT_SECONDS : options.timeoutSeconds());
        long start = System.nanoTime();
        Answer answer = chain.size() == 1
                ? retrySameModel(client, body, requested, thinking)
                : tryEachModel(client, body, List.copyOf(chain), thinking);
        log.info("Gemini request done: answer from {} after {} ms in total", answer.model(), millisSince(start));
        return answer;
    }

    private static String thinkingLabel(Options options) {
        return options.hasThinking() ? "\"" + options.thinkingLevel().trim() + "\"" : "model default";
    }

    /** Why a model gave no answer, for the log. */
    private static String failure(GeminiException e) {
        String reason = switch (e.getGeminiReason()) {
            case OVERLOADED -> "busy";
            case RATE_LIMITED -> "rate limited";
            default -> "failed";
        };
        return e.getUpstreamStatus() > 0 ? reason + " (" + e.getUpstreamStatus() + ")" : reason;
    }

    /**
     * Fallback chain: a busy (503), rate-limited (429), unreachable or too slow
     * model is skipped right away,
     * without a pause: an overloaded model often stays busy for minutes.
     */
    private Answer tryEachModel(RestClient client, Map<String, Object> body, List<String> chain, String thinking) {
        GeminiException last = null;
        for (int i = 0; i < chain.size(); i++) {
            String current = chain.get(i);
            String step = "model " + (i + 1) + "/" + chain.size();
            long start = System.nanoTime();
            String outcome;
            try {
                return new Answer(sendOnce(client, body, current, step, thinking, start), current);
            } catch (GeminiException e) {
                if (e.getGeminiReason() != GeminiException.Reason.OVERLOADED
                        && e.getGeminiReason() != GeminiException.Reason.RATE_LIMITED) {
                    log.warn("Gemini {} ({}) {} after {} ms: {}, not trying other models", current, step,
                            failure(e), millisSince(start), e.getReason());
                    throw e;
                }
                last = e;
                outcome = failure(e);
            } catch (RestClientException e) {
                failIfUnreadable(e);
                outcome = isTimeout(e) ? "timed out" : "unreachable";
                last = new GeminiException(GeminiException.Reason.OVERLOADED, "Gemini timed out or unreachable");
            }
            if (i + 1 < chain.size()) {
                log.warn("Gemini {} ({}) {} after {} ms, asking {} next", current, step, outcome,
                        millisSince(start), chain.get(i + 1));
            } else {
                log.warn("Gemini {} ({}) {} after {} ms, no more models to try", current, step, outcome,
                        millisSince(start));
            }
        }
        log.warn("All Gemini models are busy: {}", chain);
        throw last != null ? last
                : new GeminiException(GeminiException.Reason.OVERLOADED, "No Gemini model configured");
    }

    /**
     * No fallback models: the same model is asked again after growing pauses while
     * it is overloaded.
     */
    private Answer retrySameModel(RestClient client, Map<String, Object> body, String current, String thinking) {
        for (int attempt = 1;; attempt++) {
            String step = "attempt " + attempt + "/" + MAX_ATTEMPTS;
            long start = System.nanoTime();
            try {
                return new Answer(sendOnce(client, body, current, step, thinking, start), current);
            } catch (GeminiException e) {
                log.warn("Gemini {} ({}) {} after {} ms", current, step, failure(e), millisSince(start));
                if (!e.isRetryable() || attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                pauseBeforeRetry(attempt);
            } catch (RestClientException e) {
                failIfUnreadable(e);
                // A timeout means Gemini is slow, not briefly overloaded: trying again would
                // only double the wait.
                if (isTimeout(e)) {
                    log.warn("Gemini {} timed out after {} ms", current, millisSince(start));
                    throw new GeminiException(GeminiException.Reason.OVERLOADED, "Gemini timed out");
                }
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

    /**
     * Anything but a timeout or a connection problem: Gemini answered something we
     * can't read.
     */
    private static void failIfUnreadable(RestClientException e) {
        if (!isTimeout(e) && !(e instanceof ResourceAccessException)) {
            log.warn("Unreadable Gemini response", e);
            throw new GeminiException(GeminiException.Reason.FAILED, "Unreadable Gemini response");
        }
    }

    private static boolean isTimeout(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SocketTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private String sendOnce(RestClient client, Map<String, Object> body, String model, String step,
            String thinking, long start) {
        log.info("Asking Gemini model {} ({}, thinking level {})...", model, step, thinking);
        GenerateResponse response = client.post()
                .uri("/models/{model}:generateContent", model)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(GenerateResponse.class);

        // what took the time: thinking tokens vs. answer tokens, and why the model
        // stopped
        Usage usage = response == null ? null : response.usageMetadata();
        String finishReason = response == null || response.candidates() == null || response.candidates().isEmpty()
                ? null
                : response.candidates().getFirst().finishReason();
        // Gemini leaves a count out when it is 0 (e.g. no thinking tokens when the model didn't think)
        log.info("Gemini {} answered in {} ms ({}): finish {}, tokens: prompt {}, thinking {}, answer {}",
                model, millisSince(start), step, finishReason,
                usage == null ? 0 : orZero(usage.promptTokenCount()),
                usage == null ? 0 : orZero(usage.thoughtsTokenCount()),
                usage == null ? 0 : orZero(usage.candidatesTokenCount()));
        if ("MAX_TOKENS".equals(finishReason)) {
            throw new GeminiException(GeminiException.Reason.FAILED, "Gemini answer was cut off (MAX_TOKENS)");
        }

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

    /**
     * Reads Gemini's JSON answer into {@code type}. Unreadable JSON fails like any
     * other Gemini error
     * ({@link GeminiException.Reason#FAILED}), so the frontend gets the usual
     * {"code", "message"} body.
     */
    public static <T> T readAnswer(ObjectMapper objectMapper, String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            log.warn("Unreadable Gemini answer: {}", json, e);
            throw new GeminiException(GeminiException.Reason.FAILED, "Gemini returned invalid JSON");
        }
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

    private static int orZero(Integer count) {
        return count == null ? 0 : count;
    }

    private static long millisSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static boolean isSet(String s) {
        return s != null && !s.isBlank();
    }

    private static List<String> clean(List<String> models) {
        List<String> result = new ArrayList<>();
        if (models != null) {
            models.stream().filter(GeminiClient::isSet).map(String::trim).forEach(result::add);
        }
        return List.copyOf(result);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GenerateResponse(List<Candidate> candidates, Usage usageMetadata) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Usage(Integer promptTokenCount, Integer candidatesTokenCount, Integer thoughtsTokenCount) {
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
