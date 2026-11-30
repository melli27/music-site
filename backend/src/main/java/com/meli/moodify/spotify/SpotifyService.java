package com.meli.moodify.spotify;

import com.meli.moodify.spotify.dto.Artist;
import com.meli.moodify.spotify.dto.Playlist;
import com.meli.moodify.spotify.dto.RecentTracks;
import com.meli.moodify.spotify.dto.SpotifyUser;
import com.meli.moodify.spotify.dto.TopItems;
import com.meli.moodify.spotify.dto.Track;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * All calls to the Spotify Web API. Errors (401, 403, 429, ...) are thrown as
 * RestClientResponseException and forwarded to the frontend by UpstreamErrorHandler.
 */
@Service
public class SpotifyService {

    static final String BASE_URL = "https://api.spotify.com/v1";

    private final RestClient restClient;

    public SpotifyService(RestClient.Builder builder) {
        this.restClient = builder.baseUrl(BASE_URL).build();
    }

    public SpotifyUser getUser(@NonNull String token) {
        return get(token, uri -> uri.path("/me").build(), new ParameterizedTypeReference<>() {
        });
    }

    public TopItems<Playlist> getPlaylists(@NonNull String token, int limit, int offset) {
        return get(token, uri -> uri.path("/me/playlists")
                .queryParam("limit", limit)
                .queryParam("offset", offset)
                .build(), new ParameterizedTypeReference<>() {
        });
    }

    public TopItems<Artist> getTopArtists(@NonNull String token, TimeRange timeRange, int limit, int offset) {
        return get(token, uri -> topItemsUri(uri, "artists", timeRange, limit, offset), new ParameterizedTypeReference<>() {
        });
    }

    public TopItems<Track> getTopTracks(@NonNull String token, TimeRange timeRange, int limit, int offset) {
        return get(token, uri -> topItemsUri(uri, "tracks", timeRange, limit, offset), new ParameterizedTypeReference<>() {
        });
    }

    /** {@code after} and {@code before} are Unix timestamps in ms; 0 = not set. Spotify allows only one of them. */
    public RecentTracks getRecentTracks(@NonNull String token, int limit, long after, long before) {
        return get(token, uri -> {
            uri.path("/me/player/recently-played").queryParam("limit", limit);
            if (after > 0) {
                uri.queryParam("after", after);
            } else if (before > 0) {
                uri.queryParam("before", before);
            }
            return uri.build();
        }, new ParameterizedTypeReference<>() {
        });
    }

    /** Track search; Spotify allows at most 10 results per call. */
    public List<Track> searchTracks(@NonNull String token, String query, int limit) {
        SearchResult result = get(token, uri -> uri.path("/search")
                .queryParam("q", "{q}")
                .queryParam("type", "track")
                .queryParam("limit", Math.min(limit, 10))
                .build(query), new ParameterizedTypeReference<>() {
        });
        return result == null || result.tracks() == null || result.tracks().items() == null ? List.of()
                : result.tracks().items().stream().filter(Objects::nonNull).toList();
    }

    /** Creates a playlist for the logged-in user (needs the playlist-modify-* scope). */
    public Playlist createPlaylist(@NonNull String token, String name, String description, boolean isPublic) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", description);
        body.put("public", isPublic);
        return restClient.post()
                .uri("/me/playlists")
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Playlist.class);
    }

    /** Changes name and description of one of the user's playlists. */
    public void updatePlaylistDetails(@NonNull String token, String playlistId, String name, String description) {
        restClient.put()
                .uri("/playlists/{id}", playlistId)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", name, "description", description))
                .retrieve()
                .toBodilessEntity();
    }

    /** Replaces all tracks of a playlist: the first 100 overwrite the old ones, the rest is appended. */
    public void replacePlaylistItems(@NonNull String token, String playlistId, List<String> uris) {
        int first = Math.min(MAX_ITEMS_PER_REQUEST, uris.size());
        restClient.put()
                .uri("/playlists/{id}/items", playlistId)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("uris", uris.subList(0, first)))
                .retrieve()
                .toBodilessEntity();
        addPlaylistItems(token, playlistId, uris.subList(first, uris.size()));
    }

    /**
     * Removes a playlist from the user's library (Spotify's way of deleting it). Spotify may answer 403,
     * because its docs ask for scopes moodify doesn't request.
     */
    public void removePlaylist(@NonNull String token, String playlistId) {
        restClient.delete()
                .uri(uri -> uri.path("/me/library").queryParam("uris", "{uri}").build("spotify:playlist:" + playlistId))
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .toBodilessEntity();
    }

    /** Appends tracks to a playlist, 100 per request (Spotify's limit). */
    public void addPlaylistItems(@NonNull String token, String playlistId, List<String> uris) {
        for (int from = 0; from < uris.size(); from += MAX_ITEMS_PER_REQUEST) {
            List<String> chunk = uris.subList(from, Math.min(from + MAX_ITEMS_PER_REQUEST, uris.size()));
            restClient.post()
                    .uri("/playlists/{id}/items", playlistId)
                    .headers(headers -> headers.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("uris", chunk))
                    .retrieve()
                    .toBodilessEntity();
        }
    }

    static final int MAX_ITEMS_PER_REQUEST = 100;

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SearchResult(TopItems<Track> tracks) {
    }

    private static URI topItemsUri(UriBuilder uri, String type, TimeRange timeRange, int limit, int offset) {
        return uri.path("/me/top/" + type)
                .queryParam("time_range", timeRange.name())
                .queryParam("limit", limit)
                .queryParam("offset", offset)
                .build();
    }

    private <T> T get(String token, Function<UriBuilder, URI> uri, ParameterizedTypeReference<T> type) {
        return restClient.get()
                .uri(uri)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(type);
    }
}
