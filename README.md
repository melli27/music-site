# moodify

**See what your Spotify listening says about you, and turn a sentence into a playlist.**

![Demo: typing "Rain, coffee, lo-fi", getting a playlist draft and saving it to Spotify](docs/images/demo.gif)

**Contents:** [Overview](#overview) · [Why I built this](#why-i-built-this) · [Screenshots](#screenshots) · [Tech stack](#tech-stack) · [Getting started](#getting-started) · [Running the tests](#running-the-tests) · [Known issues](#known-issues) · [To do](#to-do)

## Overview

moodify is a web app that connects to your Spotify account and helps you understand and use your own music taste. After logging in with Spotify, you can:

- **See your listening habits:** your top artists, tracks and genres for the last 4 weeks, the last 6 months or all time.
- **Discover your current mood:** how energetic, positive, danceable and acoustic your recent songs are, compared with your last 6 months.
- **Read your music profile:** an AI gives you a listener type, such as "The Lamplit Wanderer", and describes your taste in a short text. You can share it as an image.
- **Create playlists by describing them:** type "Techno for Saturday night, 130 BPM" and get a list of songs. Choose how familiar they should be, remove songs or ask for changes such as "a bit darker", then save the playlist to Spotify.
- **Listen while you browse:** play songs in a small Spotify player that stays open and keeps playing while you switch between pages.

## Why I built this

moodify is a personal project. I love music and wanted to understand my own listening beyond what Spotify Wrapped shows once a year. I also wanted playlists that fit a mood or an occasion without having to search for every song by hand.

It was also a way to learn: I wanted to build a complete application with Angular and Spring Boot, and to build real features on top of an AI model.

## Screenshots

The screenshots and the demo show the real interface with made-up artists, songs, cover pics, and AI responses. 

**Home: recently played songs and current mood**

![Home page with recently played songs and a mood analysis](docs/images/home.png)

**Statistics: top artists, tracks, genres and mood**

![Statistics page with top artists, tracks and genres](docs/images/statistics.png)

**Music profile: an AI-written description of your taste**

![Music profile page with a listener type and a description](docs/images/music-profile.png)

**Share card: the listener type as an image**

![Popup with the share image of the listener type](docs/images/share-card.png)

**Playlist per prompt: a playlist draft from a description**

![Playlist page with the prompt on the left and the suggested songs on the right](docs/images/playlist.png)

**Shared player: music keeps playing while you browse**

A song started on one page continues on all the others. This image combines the sample page with a screenshot of the real Spotify player and a real song.

![Statistics page with the Spotify player playing a song at the bottom](docs/images/player.png)

## Tech stack

| Area | Technology |
| --- | --- |
| Frontend | Angular 19, TypeScript, RxJS, SCSS, Bootstrap 5 (CSS and icons) |
| Backend | Java 21, Spring Boot 3.5, Spring Security (OAuth2 login), Spring Data JPA |
| Database | PostgreSQL 18, run with Docker Compose |
| AI | Google Gemini API with structured JSON output |
| Music data | Spotify Web API, Spotify iFrame player, FreqBlog API (audio features) |
| API docs | springdoc OpenAPI (Swagger UI) |
| Tests | JUnit 5, Spring Boot Test, H2 (backend); Jasmine, Karma (frontend) |

### How it works

Some design decisions:

- **Keys and tokens stay on the server.** The browser only holds a session cookie and a CSRF token.
- **AI suggestions are checked.** Gemini only suggests songs by name. The backend looks each one up on Spotify and drops those without a match for both title and artist.
- **Busy AI models are skipped.** If a Gemini model is overloaded, rate limited or too slow, the backend asks the next one in a configurable list.
- **API quotas are protected.** Audio features and music profiles are stored in the database, so repeat visits don't request them again.

### Project structure

```text
moodify/
├── backend/             Spring Boot API
│   └── src/main/java/com/meli/moodify/
│       ├── auth/        login status
│       ├── config/      CORS, OpenAPI, error handling
│       ├── freqblog/    audio features and their cache
│       ├── gemini/      Gemini client and fallback models
│       ├── playlist/    playlist per prompt
│       ├── profile/     AI music profile
│       ├── security/    OAuth2 login, sessions, CSRF
│       └── spotify/     Spotify Web API client
├── frontend/            Angular app
│   └── src/app/
│       ├── components/  pages, navbar and player
│       ├── dtos/        API types
│       ├── services/    API calls, login guard, interceptor
│       └── utils/       mood calculation, share image
├── docs/images/         README images
└── docker-compose.yml   PostgreSQL
```

## Getting started

### 1. Install the prerequisites

- [Git](https://git-scm.com/)
- [JDK 21](https://adoptium.net/temurin/releases/?version=21). Check with `java -version`, and make sure `JAVA_HOME` points to it.
- [Node.js](https://nodejs.org/) 20 or 22, with npm
- [Docker](https://www.docker.com/) with Docker Compose

Maven is not needed, because the project includes the Maven wrapper.

### 2. Clone the repository

```bash
git clone https://github.com/melli27/moodify.git
cd moodify
```

### 3. Get the API credentials

**Spotify (required)**

1. Create an app in the [Spotify developer dashboard](https://developer.spotify.com/dashboard) and select the Web API.
2. Add exactly this redirect URI: `http://127.0.0.1:8080/api/v1/login/oauth2/code/spotify`
3. Copy the client ID and client secret.
4. While the app is in Spotify's development mode, add every Spotify account that should be able to log in under *User Management*.

**FreqBlog (required)**: get an API key for the [FreqBlog API](https://api.freqblog.com).

**Gemini (optional)**: create an API key in [Google AI Studio](https://aistudio.google.com/). Without it, the music profile and playlist generation are unavailable, but everything else works.

### 4. Create the `.env` file

From the repository root:

```bash
cp .env.example .env
```

Then fill in the values:

| Variable | Value |
| --- | --- |
| `DB_USERNAME` | any name; the database user is created with it |
| `DB_PASSWORD` | any password |
| `SPOTIFY_CLIENT_ID` | from the Spotify dashboard |
| `SPOTIFY_CLIENT_SECRET` | from the Spotify dashboard |
| `FREQBLOG_API_KEY` | your FreqBlog key |
| `GEMINI_API_KEY` | your Gemini key, or empty |

`.env` is ignored by Git. Never commit it.

<details>
<summary>Optional Gemini settings</summary>

These can also be added to `.env`:

| Variable | Default | Meaning |
| --- | --- | --- |
| `GEMINI_MUSIC_PROFILE_MODEL` | `gemini-3.6-flash` | first model asked for the profile |
| `GEMINI_MUSIC_PROFILE_THINKING` | `low` | `low`, `medium` or `high` |
| `GEMINI_MUSIC_PROFILE_TIMEOUT_SECONDS` | `90` | timeout per model |
| `GEMINI_PLAYLIST_MODEL` | `gemini-3.8-flash` | first model asked for playlists |
| `GEMINI_PLAYLIST_THINKING` | `low` | `low`, `medium` or `high` |
| `GEMINI_PLAYLIST_TIMEOUT_SECONDS` | `25` | timeout per model |
| `GEMINI_FALLBACK_MODELS` | `gemini-3.6-flash,gemini-3.5-flash-lite` | models asked next, comma separated |

</details>

### 5. Start the database

From the repository root:

```bash
docker compose up -d postgres
```

PostgreSQL now runs on port 5432. The tables are created when the backend starts.

### 6. Start the backend

In a new terminal, from the repository root:

```bash
cd backend
```

macOS / Linux / Git Bash:

```bash
sh ./mvnw spring-boot:run
```

Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

The API runs at `http://127.0.0.1:8080/api/v1`, with [Swagger UI](http://127.0.0.1:8080/api/v1/swagger-ui/index.html) for the API documentation.

### 7. Start the frontend

In another terminal, from the repository root:

```bash
cd frontend
npm ci
npm start
```

Open **http://127.0.0.1:4200** and log in with Spotify. Use `127.0.0.1`, not `localhost`, or the login will not work.

### Building

```bash
# Backend: creates target/moodify-0.0.1-SNAPSHOT.jar
cd backend
sh ./mvnw clean package        # PowerShell: .\mvnw.cmd clean package

# Frontend: creates dist/moodify-frontend/ (run from the repository root)
cd frontend
npm run build
```

To run the packaged backend, start it from `backend/` so that it finds `.env`:

```bash
java -jar target/moodify-0.0.1-SNAPSHOT.jar
```

## Running the tests

The tests need no API keys, `.env` file or running database. The backend tests use an in-memory database, and external APIs are mocked.

### Backend (65 tests)

```bash
cd backend
sh ./mvnw test                 # PowerShell: .\mvnw.cmd test
```

To run a single test class:

```bash
sh ./mvnw test -Dtest=GeminiClientTest                  # macOS / Linux / Git Bash
```

```powershell
.\mvnw.cmd test "-Dtest=GeminiClientTest"
```

### Frontend (56 tests)

Requires Google Chrome, and `npm ci` must have been run once.

```bash
cd frontend
npm test                                                # watch mode
npm test -- --watch=false --browsers=ChromeHeadless     # single run
```

In PowerShell, use `npx ng test --watch=false --browsers=ChromeHeadless` for the single run.

## Known issues

**Pages**

- The *Privacy* and *Legal notice* links in the footer lead nowhere yet.

**Playlists**

- Refining a playlist with more than 50 songs shortens it to at most 50.
- Saving more than 200 songs fails with an error message about the description.

**AI**

- Other models are only tried when one is busy, rate limited or too slow. An unknown model name fails immediately.
- The overload message always says "We tried 3 times", regardless of how many models were asked.
- AI text can be inaccurate, and suggested songs may not match the requested tempo or mood exactly.

## To do

- [ ] Limit how often a user can call the AI features
- [ ] Add license and privacy and legal notice pages
- [ ] Add tests for the music profile page and the share image
- [ ] Reduce the initial bundle size (about 635 kB, warning limit 500 kB)
- [ ] Add a production configuration: configurable URLs, database migrations and persistent sessions