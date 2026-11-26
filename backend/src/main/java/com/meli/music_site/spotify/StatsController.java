package com.meli.music_site.spotify;

import com.meli.music_site.security.AccessTokens;
import com.meli.music_site.spotify.dto.Artist;
import com.meli.music_site.spotify.dto.RecentTracks;
import com.meli.music_site.spotify.dto.TopItems;
import com.meli.music_site.spotify.dto.Track;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Listening statistics of the logged-in user. Limits follow Spotify's range (1-50). */
@RestController
@RequestMapping("/stats")
public class StatsController {

    private final SpotifyService spotifyService;

    public StatsController(SpotifyService spotifyService) {
        this.spotifyService = spotifyService;
    }

    @GetMapping("/top-artists")
    public TopItems<Artist> topArtists(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client,
                                       @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit,
                                       @RequestParam(defaultValue = "0") @Min(0) int offset,
                                       @RequestParam TimeRange timeRange) {
        return spotifyService.getTopArtists(AccessTokens.of(client), timeRange, limit, offset);
    }

    @GetMapping("/top-tracks")
    public TopItems<Track> topTracks(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client,
                                     @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit,
                                     @RequestParam(defaultValue = "0") @Min(0) int offset,
                                     @RequestParam TimeRange timeRange) {
        return spotifyService.getTopTracks(AccessTokens.of(client), timeRange, limit, offset);
    }

    @GetMapping("/recent-tracks")
    public RecentTracks recentTracks(@RegisteredOAuth2AuthorizedClient("spotify") OAuth2AuthorizedClient client,
                                     @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit,
                                     @RequestParam(defaultValue = "0") long after,
                                     @RequestParam(defaultValue = "0") long before) {
        return spotifyService.getRecentTracks(AccessTokens.of(client), limit, after, before);
    }
}
