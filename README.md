# Music Site

Full-stack music analytics app that connects to Spotify via OAuth2, fetches user listening data, and analyses the mood of your music with audio features from FreqBlog.

## What This Project Does

- Authenticates users with Spotify OAuth2.
- Shows Spotify profile data.
- Displays top artists and top tracks across time ranges.
- Displays recently played tracks.
- Analyses the mood (energy, positivity, danceability, acousticness) of your recent and top tracks and compares it with your 6-month average.
- Shows genre shares of your top tracks.
- Writes an AI music profile (listener type, short text, traits) from your top artists, tracks and genres of the last 6 months with the Gemini API.

## Tech Stack

- Frontend: Angular 19, TypeScript, Bootstrap (CSS only)
- Backend: Spring Boot 3, Spring Security OAuth2 Client, Spring Data JPA
- Database: PostgreSQL (cache for FreqBlog audio features, so the monthly quota lasts)
- API docs: springdoc OpenAPI (Swagger UI)
- Container support: Docker Compose (PostgreSQL service)

## Project Structure

```text
music-site/
  backend/     Spring Boot API and OAuth2 integration
  frontend/    Angular client
  docker-compose.yml
```

## Prerequisites

- Java 21+
- Node.js 20+ and npm
- Docker (recommended for local PostgreSQL)
- A Spotify developer application (Client ID and Client Secret)

## Local Setup

### 1) Configure secrets (.env)

Credentials are not stored in the repository. They live in a `.env` file in the repository root, which is listed in `.gitignore` and never committed.

Copy the template and fill in your values:

```bash
cp .env.example .env
```

```properties
DB_USERNAME=your_db_user
DB_PASSWORD=your_db_password
SPOTIFY_CLIENT_ID=your_spotify_client_id
SPOTIFY_CLIENT_SECRET=your_spotify_client_secret
FREQBLOG_API_KEY=your_freqblog_api_key
GEMINI_API_KEY=your_gemini_api_key
```

`GEMINI_API_KEY` (from Google AI Studio) is optional: without it, only the music profile page is unavailable. The models can be changed per feature with `GEMINI_MUSIC_PROFILE_MODEL` and `GEMINI_PLAYLIST_MODEL`; `GEMINI_FALLBACK_MODELS` (comma separated) is tried when a model is busy.

How the values are used:

- `docker-compose.yml` reads `.env` automatically to create the PostgreSQL user.
- `backend/src/main/resources/application-dev.yml` references them as `${DB_USERNAME}`, `${SPOTIFY_CLIENT_ID}`, etc., and loads `.env` through `spring.config.import` (works whether the backend is started from the repository root or from `backend/`).
- Regular environment variables with the same names override `.env`, which is the recommended approach for production.

Important:

- Never commit `.env`. Run `git status` before committing and make sure it is not listed.
- If a secret is ever pushed to GitHub, deleting it is not enough because it stays in git history. Regenerate the Spotify client secret in the Spotify developer dashboard and change the database password.
- When adding a new secret, add its name (without the value) to `.env.example` so other developers know to set it.

### 2) Start PostgreSQL

From the repository root:

```bash
docker compose up -d postgres
```

The database uses the `DB_USERNAME` and `DB_PASSWORD` values from `.env`:

- Host: localhost
- Port: 5432
- Database: music_site

### 3) Configure Spotify OAuth

In your Spotify developer dashboard:

- Create or use an app.
- Add redirect URI: http://127.0.0.1:8080/api/v1/login/oauth2/code/spotify
- Copy the Client ID and Client Secret into `.env`.

### 4) Run Backend (Spring Boot)

From backend:

```bash
./mvnw spring-boot:run
```

Windows (PowerShell or CMD):

```bash
mvnw.cmd spring-boot:run
```

Backend defaults:

- Base URL: http://127.0.0.1:8080
- Context path: /api/v1
- Swagger UI: http://127.0.0.1:8080/api/v1/swagger-ui/index.html

### 5) Run Frontend (Angular)

From frontend:

```bash
npm install
npm start
```

Frontend runs at:

- http://127.0.0.1:4200

Use `127.0.0.1`, not `localhost`: the session and CSRF cookies are bound to the host name, and CORS only allows `http://127.0.0.1:4200` (configurable via `app.frontend-url`).

## Authentication Flow

1. Open frontend at http://127.0.0.1:4200.
2. Click Sign in.
3. Browser is redirected to backend OAuth entry point:
   - http://127.0.0.1:8080/api/v1/oauth2/authorization/spotify
4. After successful login, backend redirects to:
   - http://127.0.0.1:4200/home

The frontend uses cookie-based session authentication and sends requests with credentials (see `api.interceptor.ts`).

- API calls without a valid session get `401`; the frontend then returns to the landing page.
- CSRF protection is enabled: the backend sets an `XSRF-TOKEN` cookie, and the frontend sends it back as `X-XSRF-TOKEN` header on POST/PUT/DELETE requests.
- Logout is `POST /api/v1/logout` (with the CSRF token).

## Main API Endpoints

All endpoints are under /api/v1.

- GET /auth
  - Returns authentication status.
- GET /user-profile
  - Returns Spotify user profile.
- GET /stats/top-artists?timeRange=...&limit=...&offset=...
- GET /stats/top-tracks?timeRange=...&limit=...&offset=...
- GET /stats/recent-tracks?limit=...&after=...&before=...
- GET /playlists?limit=...&offset=...
- POST /freqblog/bulk
  - Body: up to 200 `{track, artist, isrc}` items; returns FreqBlog audio features (cached in the database).
- GET /music-profile
  - Saved AI music profile of the user; generated with Gemini on the first call.
- POST /music-profile/regenerate
  - Writes a new profile from the current listening data.
- POST /logout

Limits follow Spotify's range (1-50); other values get `400`.

## Frontend Scripts

From frontend:

- npm start: run Angular dev server
- npm run build: build app
- npm test: run unit tests (`npx ng test --watch=false --browsers=ChromeHeadless` for a single run)

## Backend Commands

From backend:

- ./mvnw test (or mvnw.cmd test on Windows); tests use an in-memory H2 database, so neither Docker nor `.env` is needed
- ./mvnw spring-boot:run (or mvnw.cmd spring-boot:run on Windows)
- npm start / npm test: shortcuts for the two commands above (Windows)

## Troubleshooting

- 401 or redirect loop:
  - Make sure Spotify redirect URI exactly matches: http://127.0.0.1:8080/api/v1/login/oauth2/code/spotify
  - Confirm backend is running on port 8080 and frontend on 4200.
- CORS issues:
  - Backend CORS allows only `app.frontend-url` (default http://127.0.0.1:4200). Open the frontend via 127.0.0.1, not localhost.
- DB connection errors:
  - Verify postgres container is healthy and credentials match backend config.

## Notes

- The backend URL of the frontend is set in `frontend/src/app/config.ts`, the frontend URL of the backend in `app.frontend-url` (`application.yml`).

## License

No license file is currently defined in this repository.