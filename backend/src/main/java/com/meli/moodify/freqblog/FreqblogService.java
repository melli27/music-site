package com.meli.moodify.freqblog;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.moodify.freqblog.dto.BulkLookupItem;
import com.meli.moodify.freqblog.dto.BulkLookupResponse;
import com.meli.moodify.freqblog.dto.BulkTrackResult;
import com.meli.moodify.freqblog.dto.FreqblogTrack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class FreqblogService {

    static final String BASE_URL = "https://api.freqblog.com";
    static final int BULK_CHUNK_SIZE = 50; // FreqBlog processes max 50 items per /bulk call

    private static final Logger log = LoggerFactory.getLogger(FreqblogService.class);

    private final RestClient restClient;
    private final FreqblogCacheRepository cache;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public FreqblogService(RestClient.Builder builder,
                           FreqblogCacheRepository cache,
                           ObjectMapper objectMapper,
                           Clock clock,
                           @Value("${freqblog.api-key}") String apiKey) {
        this.cache = cache;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.restClient = builder
                .baseUrl(BASE_URL)
                .defaultHeader("X-Api-Key", apiKey)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    // FreqBlog's status (e.g. 429 rate limit) is passed on, except 401/403 (bad key):
                    // the frontend would treat a 401 as "session expired".
                    int status = response.getStatusCode().value();
                    log.warn("FreqBlog returned {}", status);
                    throw new ResponseStatusException(
                            status == 401 || status == 403 ? HttpStatus.BAD_GATEWAY : response.getStatusCode(),
                            "FreqBlog request failed: " + status);
                })
                .build();
    }

    /**
     * Looks up many tracks at once. Cached tracks are answered from the database, duplicates are
     * sent only once, the rest goes to FreqBlog in chunks of 50. Results keep the order of {@code items}.
     */
    public BulkLookupResponse bulkLookup(List<BulkLookupItem> items) {
        Instant now = clock.instant();
        List<String> keys = items.stream().map(FreqblogService::cacheKey).toList();
        Map<String, FreqblogCacheEntry> cached = new HashMap<>();
        cache.findAllById(new LinkedHashSet<>(keys)).forEach(e -> cached.put(e.getCacheKey(), e));

        BulkTrackResult[] results = new BulkTrackResult[items.size()];
        Set<String> missKeys = new LinkedHashSet<>();
        Map<String, BulkLookupItem> missItems = new HashMap<>();

        for (int i = 0; i < items.size(); i++) {
            BulkLookupItem item = items.get(i);
            FreqblogCacheEntry entry = cached.get(keys.get(i));
            FreqblogTrack track = entry == null ? null : readTrack(entry);
            if (track != null) {
                results[i] = BulkTrackResult.fromCache(item, track);
            } else if (entry != null && entry.isUnavailableAt(now)) {
                results[i] = BulkTrackResult.unavailable(item);
            } else if (missKeys.add(keys.get(i))) {
                missItems.put(keys.get(i), item);
            }
        }

        Map<String, BulkTrackResult> fetched = new HashMap<>();
        List<FreqblogCacheEntry> toSave = new ArrayList<>();
        int requestsUsed = 0;
        int skipped = 0;
        String hint = null;

        List<String> missList = List.copyOf(missKeys);
        for (int start = 0; start < missList.size(); start += BULK_CHUNK_SIZE) {
            List<String> chunkKeys = missList.subList(start, Math.min(start + BULK_CHUNK_SIZE, missList.size()));
            BulkLookupResponse response = fetchChunk(chunkKeys.stream().map(missItems::get).toList());

            // FreqBlog returns the results in the same order as the request items
            for (int j = 0; j < chunkKeys.size() && j < response.results().size(); j++) {
                String key = chunkKeys.get(j);
                BulkTrackResult result = response.results().get(j);
                fetched.put(key, result);
                FreqblogCacheEntry entry = toCacheEntry(key, result, now);
                if (entry != null) {
                    toSave.add(entry);
                }
            }
            requestsUsed += response.requestsUsed();
            skipped += response.skipped();
            if (response.hint() != null) {
                hint = response.hint();
            }
        }
        cache.saveAll(toSave);

        for (int i = 0; i < results.length; i++) {
            if (results[i] == null) {
                // duplicates share the result of their first occurrence; unanswered items count as not found
                BulkTrackResult result = fetched.get(keys.get(i));
                results[i] = result != null ? result : BulkTrackResult.notFound(items.get(i));
            }
        }

        List<BulkTrackResult> resultList = List.of(results);
        int found = (int) resultList.stream().filter(BulkTrackResult::found).count();
        return new BulkLookupResponse(resultList, found, resultList.size() - found, requestsUsed, skipped, hint);
    }

    private BulkLookupResponse fetchChunk(List<BulkLookupItem> chunk) {
        BulkLookupResponse response = restClient.post()
                .uri("/bulk")
                .contentType(MediaType.APPLICATION_JSON)
                .body(chunk)
                .retrieve()
                .body(BulkLookupResponse.class);
        if (response == null || response.results() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Empty response from FreqBlog /bulk");
        }
        return response;
    }

    /** Found tracks are cached for good; terminal (unavailable) ones until retry_after_days; queued ones not at all. */
    private FreqblogCacheEntry toCacheEntry(String key, BulkTrackResult result, Instant now) {
        if (result.found() && result.result() != null) {
            try {
                return FreqblogCacheEntry.found(key, objectMapper.writeValueAsString(result.result()), now);
            } catch (JsonProcessingException e) {
                log.warn("Could not serialize FreqBlog result for {}", key, e);
                return null;
            }
        }
        if (Boolean.TRUE.equals(result.terminal())) {
            int days = result.retryAfterDays() != null ? result.retryAfterDays() : 1;
            return FreqblogCacheEntry.unavailable(key, now.plus(Duration.ofDays(days)), now);
        }
        return null;
    }

    private FreqblogTrack readTrack(FreqblogCacheEntry entry) {
        if (entry.getTrackJson() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(entry.getTrackJson(), FreqblogTrack.class);
        } catch (JsonProcessingException e) {
            log.warn("Ignoring unreadable cache entry {}", entry.getCacheKey(), e);
            return null; // treated as a miss and overwritten on the next lookup
        }
    }

    /** ISRC if available (exact), otherwise normalized track + artist name. */
    static String cacheKey(BulkLookupItem item) {
        String key;
        if (item.isrc() != null && !item.isrc().isBlank()) {
            key = "isrc:" + item.isrc().replace("-", "").trim().toUpperCase(Locale.ROOT);
        } else {
            String artist = item.artist() == null ? "" : item.artist().trim().toLowerCase(Locale.ROOT);
            key = "name:" + item.track().trim().toLowerCase(Locale.ROOT) + "|" + artist;
        }
        return key.length() > FreqblogCacheEntry.MAX_KEY_LENGTH ? key.substring(0, FreqblogCacheEntry.MAX_KEY_LENGTH) : key;
    }
}
