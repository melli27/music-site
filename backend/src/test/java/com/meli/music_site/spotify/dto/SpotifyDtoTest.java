package com.meli.music_site.spotify.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SpotifyDtoTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void thumbnailIsTheSmallestImageOfAtLeast160PxOrTheLargest() {
        assertThat(Image.thumbnailUrl(List.of(new Image("640", 640, 640), new Image("300", 300, 300),
                new Image("64", 64, 64)))).isEqualTo("300");
        assertThat(Image.thumbnailUrl(List.of(new Image("64", 64, 64), new Image("100", 100, 100))))
                .isEqualTo("100");
        assertThat(Image.thumbnailUrl(null)).isNull();
    }

    @Test
    void trackHelpers() throws Exception {
        Track track = mapper.readValue("""
                {"name": "Moanin'", "artists": [{"name": "Art Blakey"}, {"name": "Lee Morgan"}],
                 "album": {"images": [{"url": "300", "width": 300}]}}""", Track.class);

        assertThat(track.artistNames()).isEqualTo("Art Blakey, Lee Morgan");
        assertThat(track.firstArtistName()).isEqualTo("Art Blakey");
        assertThat(track.coverUrl()).isEqualTo("300");
        assertThat(TopItems.itemsOf(null)).isEmpty();
        assertThat(RecentTracks.tracksOf(null)).isEmpty();
    }

    @Test
    void playlistReadsTracksAndItemsAndSendsTracks() throws Exception {
        // creating a playlist returns both keys
        Playlist both = mapper.readValue("""
                {"id": "p1", "tracks": {"href": "t", "total": 3}, "items": {"href": "i", "total": 3}}""",
                Playlist.class);
        Playlist onlyItems = mapper.readValue("""
                {"id": "p2", "items": {"href": "i", "total": 5}}""", Playlist.class);

        assertThat(both.tracks().href()).isEqualTo("t");
        assertThat(onlyItems.tracks().total()).isEqualTo(5);
        JsonNode json = mapper.valueToTree(onlyItems);
        assertThat(json.get("tracks").get("total").asInt()).isEqualTo(5);
        assertThat(json.has("items")).isFalse();
    }

    @Test
    void helpersAreNotSentToTheFrontend() throws Exception {
        Track track = mapper.readValue("""
                {"name": "x", "artists": [{"name": "a", "images": []}], "album": {"images": []}}""", Track.class);

        JsonNode json = mapper.valueToTree(track);

        assertThat(json.has("artist_names") || json.has("artistNames")).isFalse();
        assertThat(json.has("cover_url") || json.has("coverUrl")).isFalse();
        assertThat(json.get("artists").get(0).has("image_url")).isFalse();
    }
}
