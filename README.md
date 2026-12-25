# Krikbuzz Live

A real-time, mobile-first cricket match centre with AI. React (Vite) front end, Spring Boot back end, Supabase Postgres.

## Features

**Matches**
- An always-live `demo` match: a built-in simulator plays 20-over matches one after another, a ball every 2.5 seconds.
- Real live matches from the Sportmonks Cricket API.
- Completed matches with search, "Load more", full scorecards and ball-by-ball.
- Match banners with team colours, scores and team logos (from Sportmonks).

**Realtime**
- WebSocket feed with replay: `/ws?matchId=<id>&since=<seq>` sends every missed ball in order, then live ones.
- `seq` keeps increasing, also from one demo match to the next.

**Fans**
- Over predictions (`0-5`, `6-10`, `11+`): 10 points for the right bucket, 3 for the one next to it, with a live leaderboard.
- Live chat: 5 messages per 10 seconds, with abusive messages blocked (HTTP 422).

**AI**
- A line of commentary for each ball, written in the background from that ball's data only. If the AI is unavailable, a plain line is kept. For the demo it runs only while someone is watching, to protect the free quota.
- "Ask the match": the AI only works out what is being asked. The server calculates every number from stored data and says so when it cannot answer.

**Accounts**
- Sign up and log in, with `fan` and `admin` roles enforced on the server.
- "Remember me" for 7 days. Otherwise closing the tab logs you out.
- Profile with username and picture, sign out, and delete account. Re-registering with the same email returns the same player ID (UID).
- Admin page: registered, online, offline and blocked users, with block and unblock.

## Architecture

    Browser (React) ──REST──> Spring Boot ──> Supabase Postgres
          ▲                      │  ├──> Sportmonks (live matches)
          └──────WebSocket───────┘  ├──> Groq / Gemini (AI)
                                    └──> Redis (optional, 2+ instances)

- Each ball is saved to the database, then served from memory and pushed over the WebSocket.
- Balls and chat are reloaded after a restart. Only the current and previous demo matches are kept.
- A reconnecting client sends its last `seq` and receives everything after it.

### Running more than one instance (Redis pub/sub)
Set `REDIS_URL` to turn this on. One instance takes a lock in Redis and becomes the **leader**: only it bowls the demo, polls live balls, scores predictions and syncs history. It publishes each event, and every instance delivers it to its own WebSocket clients. The chat rate limit is shared through Redis. If the leader stops, another takes over. Pub/sub does not store messages, so an instance that misses a ball reloads from the database.

Leave `REDIS_URL` empty to run a single instance. No Redis is needed then.

## Requirements
- JDK 25 (set `JAVA_HOME`)
- Node.js 20.19 or newer
- A Supabase project
- A Sportmonks token (for real matches; the demo works without it)

## Setup

1. In Supabase, open **SQL Editor** and run the files in `supabase/` in order, from `001_app_users.sql` to `009_live_storage.sql`.
2. Copy `.env.example` to `.env` in the repo root and fill it in. **Never commit or share `.env`.**

| Setting | Purpose |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Supabase Session pooler |
| `JWT_SECRET` | At least 32 characters |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NAME` | Admin account created on first start |
| `SPORTMONKS_TOKEN` | Real match data |
| `AI_API_KEY`, `AI_BACKUP_API_KEY` | Groq and (optional) Gemini keys |
| `REQUIRE_EMAIL_CONFIRMATION` | `false` (default) returns a token at signup, as the API contract expects. `true` asks for an emailed code |
| `MAIL_*` | Email settings for those codes |
| `REDIS_URL` | Optional, for 2+ instances: `redis://default:PASSWORD@HOST:PORT` (`rediss://` with TLS) |

## Run

Backend (PowerShell):

    cd backend
    .\mvnw spring-boot:run

Frontend (second terminal):

    cd frontend
    npm install
    npm run dev

Open http://localhost:5173. Health check: http://localhost:8080/api/health.

### Trying two instances
Set `REDIS_URL`, then from `backend`:

    .\mvnw package -DskipTests
    java -jar target\krikbuzz-live-backend-0.1.0.jar

In a second terminal, also in `backend`:

    $env:SERVER_PORT=8081
    java -jar target\krikbuzz-live-backend-0.1.0.jar

On the frontend page, this browser console line listens to the second instance:

    new WebSocket('ws://localhost:8081/ws?matchId=demo').onmessage = e => console.log(e.data)

## Tests

    cd backend
    .\mvnw test

Tests use an in-memory database and need no Supabase or Redis.

## API

Send `Authorization: Bearer <token>` where a login is needed.

| Endpoint | Who |
|---|---|
| `GET /api/health` | anyone |
| `POST /api/auth/signup` `{email, password, name}`, `/login` `{email, password}` | anyone |
| `POST /api/auth/verify`, `/resend-confirmation` | anyone |
| `GET /api/auth/me`, `POST /api/auth/logout`, `/delete-account` | logged in |
| `GET /api/matches` (always includes `demo`), `/api/matches/{id}`, `/api/matches/{id}/balls?since=<seq>` | anyone |
| `POST /api/matches/{id}/predictions` `{innings, over, bucket}` | logged in |
| `GET /api/matches/{id}/predictions/mine` | logged in |
| `GET /api/matches/{id}/leaderboard` | anyone |
| `POST /api/matches/{id}/chat` `{text}` | logged in |
| `POST /api/matches/{id}/ask` `{question}` | logged in |
| `POST /api/matches/demo/simulate` | admin |
| `GET`, `PUT /api/profile`; `PUT`, `DELETE /api/profile/avatar` | logged in |
| `GET /api/users/{uid}/avatar` | anyone |
| `GET /api/history/matches?query=&limit=&offset=`, `/{id}`, `/{id}/balls` | anyone |
| `POST /api/history/load-more` | anyone |
| `GET /api/teams/logos` | anyone |
| `GET /api/admin/users`, `PUT /api/admin/users/{uid}/blocked` | admin |
| `/api/feed/status`, `/history`, `/sample`, `/extras` | admin |
| `WS /ws?matchId=<id>&since=<seq>` | anyone |

## Known limitations
- The WebSocket server sends to clients one at a time, so a slow client can delay others. Not yet load-tested with 50 clients.
- Fans can predict any future over, not only the next one. An over cut short is not scored.
- The innings summary highlights are calculated, not AI-written.
- The "Ask the match" rate limit is counted per instance.
- Allowed web origins are set to `http://localhost:5173` in `WebConfig.java`. Add the live address before deploying.
- Not yet done: push notifications, offline PWA, voice questions.
