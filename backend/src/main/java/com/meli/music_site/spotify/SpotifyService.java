package com.meli.music_site.spotify;

import com.meli.music_site.spotify.dto.Artist;
import com.meli.music_site.spotify.dto.Playlist;
import com.meli.music_site.spotify.dto.RecentTracks;
import com.meli.music_site.spotify.dto.SpotifyUser;
import com.meli.music_site.spotify.dto.TopItems;
import com.meli.music_site.spotify.dto.Track;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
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
