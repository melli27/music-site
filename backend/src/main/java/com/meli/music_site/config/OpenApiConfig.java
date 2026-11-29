package com.meli.music_site.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.OAuthScope;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;

@OpenAPIDefinition(
        info = @Info(
                title = "Moodify API",
                description = "Backend for Moodify: Spotify statistics, FreqBlog mood analysis and AI playlists",
                version = "1.0"
        ),
        servers = @Server(description = "Local", url = "http://127.0.0.1:8080/api/v1"),
        security = @SecurityRequirement(name = "spotify")
)
@SecurityScheme(
        name = "spotify",
        description = "Log in with Spotify (session cookie)",
        type = SecuritySchemeType.OAUTH2,
        flows = @OAuthFlows(
                authorizationCode = @OAuthFlow(
                        authorizationUrl = "https://accounts.spotify.com/authorize",
                        tokenUrl = "https://accounts.spotify.com/api/token",
                        scopes = {
                                // keep in sync with spring.security.oauth2.client.registration.spotify.scope
                                @OAuthScope(name = "user-read-private", description = "Profile (country, product)"),
                                @OAuthScope(name = "user-read-email", description = "Email address"),
                                @OAuthScope(name = "playlist-read-private", description = "Private playlists"),
                                @OAuthScope(name = "playlist-modify-private", description = "Create private playlists"),
                                @OAuthScope(name = "user-top-read", description = "Top artists and tracks"),
                                @OAuthScope(name = "user-read-recently-played", description = "Recently played tracks")
                        }
                )
        )
)
public class OpenApiConfig {
}
