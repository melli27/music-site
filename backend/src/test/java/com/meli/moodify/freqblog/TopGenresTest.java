package com.meli.moodify.freqblog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.meli.moodify.freqblog.dto.BulkLookupResponse;
import com.meli.moodify.freqblog.dto.GenreShare;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TopGenresTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void countsTheGenreOfEachFoundTrackAndTiesKeepTheOrder() throws Exception {
        BulkLookupResponse response = mapper.readValue("""
                {"results": [
                  {"found": true, "result": {"genre": "rock"}},
                  {"found": true, "result": {"genre": "neo-soul"}},
                  {"found": true, "result": {"genre": "Neo Soul"}},
                  {"found": true, "result": {"genre": "ambient"}},
                  {"found": true, "result": {"genre": " "}},
                  {"found": true, "result": {}},
                  {"found": false, "result": null}
                ]}""", BulkLookupResponse.class);

        assertThat(response.topGenres()).containsExactly(
                new GenreShare("Neo-Soul", 50), new GenreShare("Rock", 25), new GenreShare("Ambient", 25));
    }

    @Test
    void genresAreSentToTheFrontend() throws Exception {
        JsonNode json = mapper.valueToTree(mapper.readValue("""
                {"results": [{"found": true, "result": {"genre": "rock"}}]}""", BulkLookupResponse.class));

        assertThat(json.at("/top_genres/0/name").asText()).isEqualTo("Rock");
        assertThat(json.at("/top_genres/0/percent").asInt()).isEqualTo(100);
    }

    @Test
    void noTracksMeansNoGenres() {
        assertThat(new BulkLookupResponse(null, 0, 0, 0, 0, null).topGenres()).isEmpty();
    }

    @Test
    void genreNamesAreFormattedForDisplay() {
        assertThat(TopGenres.displayName("uk hip hop")).isEqualTo("UK Hip Hop");
        assertThat(TopGenres.displayName("neo-soul")).isEqualTo("Neo-Soul");
        assertThat(TopGenres.displayName("R&B")).isEqualTo("R&B");
    }
}
