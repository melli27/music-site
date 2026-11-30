package com.meli.moodify.freqblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.moodify.freqblog.dto.BulkLookupItem;
import com.meli.moodify.freqblog.dto.BulkLookupResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** FreqBlog lookups against a mocked FreqBlog API and the real (in-memory) cache table. */
@DataJpaTest
@ActiveProfiles("test")
class FreqblogServiceTest {

    private static final String BULK_URL = FreqblogService.BASE_URL + "/bulk";
    private static final Instant START = Instant.parse("2026-11-26T12:00:00Z");

    @Autowired
    private FreqblogCacheRepository repository;

    private MockRestServiceServer server;
    private MutableClock clock;
    private FreqblogService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        clock = new MutableClock(START);
        service = new FreqblogService(builder, repository, new ObjectMapper(), clock, "test-key");
    }

    @Test
    void badKeyIsBadGatewayNotUnauthorizedButRateLimitIsPassedOn() {
        assertThat(statusWhenFreqblogAnswers(401)).isEqualTo(502);
        assertThat(statusWhenFreqblogAnswers(403)).isEqualTo(502);
        assertThat(statusWhenFreqblogAnswers(429)).isEqualTo(429);
    }

    private int statusWhenFreqblogAnswers(int status) {
        server.reset();
        server.expect(requestTo(BULK_URL)).andRespond(withStatus(HttpStatus.valueOf(status)));
        return catchThrowableOfType(ResponseStatusException.class,
                () -> service.bulkLookup(List.of(new BulkLookupItem("Song", "Artist", null))))
                .getStatusCode().value();
    }

    @Test
    void foundTracksAreCachedInTheDatabase() {
        server.expect(ExpectedCount.once(), requestTo(BULK_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Api-Key", "test-key"))
                .andRespond(withSuccess(response(found("Song", 0.7)), MediaType.APPLICATION_JSON));

        BulkLookupResponse first = service.bulkLookup(List.of(item("Song")));
        BulkLookupResponse second = service.bulkLookup(List.of(item("Song")));

        server.verify(); // only one HTTP call
        assertThat(first.results().getFirst().result().energy()).isEqualTo(0.7);
        assertThat(second.results().getFirst().found()).isTrue();
        assertThat(second.results().getFirst().result().energy()).isEqualTo(0.7);
        assertThat(second.requestsUsed()).isZero();
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void duplicatesAreSentOnceAndShareTheResult() {
        server.expect(requestTo(BULK_URL))
                .andExpect(jsonPath("$.length()").value(1))
                .andRespond(withSuccess(response(found("Song", 0.5)), MediaType.APPLICATION_JSON));

        BulkLookupResponse result = service.bulkLookup(List.of(item("Song"), item("song "), item("Song")));

        assertThat(result.results()).hasSize(3).allMatch(r -> r.found() && r.result().energy() == 0.5);
        assertThat(result.found()).isEqualTo(3);
    }

    @Test
    void unavailableTracksAreNotAskedAgainBeforeRetryDate() {
        server.expect(ExpectedCount.twice(), requestTo(BULK_URL))
                .andRespond(withSuccess(response(unavailable("Rare", 2)), MediaType.APPLICATION_JSON));

        service.bulkLookup(List.of(item("Rare")));
        clock.advance(Duration.ofDays(1));
        BulkLookupResponse cached = service.bulkLookup(List.of(item("Rare"))); // no HTTP call
        clock.advance(Duration.ofDays(2));
        service.bulkLookup(List.of(item("Rare"))); // retry date passed -> asked again

        server.verify();
        assertThat(cached.results().getFirst().found()).isFalse();
        assertThat(cached.results().getFirst().terminal()).isTrue();
    }

    @Test
    void queuedTracksAreNotCached() {
        String queued = """
                {"track": "New", "found": false, "backfill_status": "queued"}""";
        server.expect(ExpectedCount.twice(), requestTo(BULK_URL))
                .andRespond(withSuccess(response(queued), MediaType.APPLICATION_JSON));

        service.bulkLookup(List.of(item("New")));
        service.bulkLookup(List.of(item("New")));

        server.verify();
        assertThat(repository.count()).isZero();
    }

    @Test
    void moreThan50MissesAreSplitIntoChunks() {
        List<BulkLookupItem> items = IntStream.range(0, 60).mapToObj(i -> item("Song " + i)).toList();
        server.expect(requestTo(BULK_URL))
                .andExpect(jsonPath("$.length()").value(50))
                .andRespond(withSuccess(response(IntStream.range(0, 50).mapToObj(i -> found("Song " + i, 0.1))
                        .toArray(String[]::new)), MediaType.APPLICATION_JSON));
        server.expect(requestTo(BULK_URL))
                .andExpect(jsonPath("$.length()").value(10))
                .andRespond(withSuccess(response(IntStream.range(50, 60).mapToObj(i -> found("Song " + i, 0.9))
                        .toArray(String[]::new)), MediaType.APPLICATION_JSON));

        BulkLookupResponse result = service.bulkLookup(items);

        server.verify();
        assertThat(result.found()).isEqualTo(60);
        assertThat(result.results().get(59).result().energy()).isEqualTo(0.9); // order is kept
    }

    private static BulkLookupItem item(String track) {
        return new BulkLookupItem(track, "Artist", null);
    }

    private static String found(String track, double energy) {
        return """
                {"track": "%s", "found": true,
                 "result": {"track_name": "%s", "artist_name": "Artist", "energy": %s, "valence": 0.5}}"""
                .formatted(track, track, energy);
    }

    private static String unavailable(String track, int retryAfterDays) {
        return """
                {"track": "%s", "found": false, "backfill_status": "unavailable", "terminal": true,
                 "retry_after_days": %d}""".formatted(track, retryAfterDays);
    }

    private static String response(String... results) {
        long found = java.util.Arrays.stream(results).filter(r -> r.contains("\"found\": true")).count();
        return """
                {"results": [%s], "found": %d, "not_found": %d, "requests_used": %d, "skipped": 0}"""
                .formatted(String.join(",", results), found, results.length - found, results.length);
    }

    /** Clock that tests can move forward. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
