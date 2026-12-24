# Krikbuzz Live

Live cricket match centre. React (Vite) front end, Spring Boot back end, Supabase Postgres.

## What works
- Live matches and ball-by-ball feed from the Sportmonks Cricket API, pushed to fans over a WebSocket with reconnect replay (`/ws?matchId=&since=`).
- Accounts: signup with a 6-digit email code, login, roles `fan` and `admin`, tokens signed by the server.
- Over predictions (`0-5`, `6-10`, `11+`), scoring after each over, and a live leaderboard.
- Completed matches: the home page lists finished matches (search and "Load more"), and each one opens a full scorecard with batting, bowling and ball-by-ball. Anyone can browse them, no login needed.
- "Ask the match" works on live and completed matches (login needed). A free-tier AI only works out what is being asked; the server calculates the answer from the match data. If the data is not there, it says so.
- A demo match (below completed matches) replays from the database: the built-in match, then saved completed matches of up to 20 overs, in turn. Everyone sees the same ball at the same time; it has its own chat and leaderboard, cleared at each replay.
- Profiles: every account has a permanent player ID (uid). Fans can change their username and picture (stored in Supabase, resized to 128x128, at most 20 KB), shown in chat and leaderboards.
- Live fan chat: messages arrive over the WebSocket, 5 per 10 seconds per fan, abusive messages are refused (HTTP 422). AI commentary comes later.

## Requirements
JDK 25 (set `JAVA_HOME`), Node.js 20.19+, a Supabase project, a Sportmonks key. The backend uses the Maven Wrapper.

## One-time setup
1. In Supabase, open **SQL Editor** and run these files from `supabase/`, in order: `001_app_users.sql`, `002_verification_codes.sql`, `003_predictions.sql`, `004_history.sql`, `005_demo.sql`, `006_demo_rotation.sql`, `007_profiles.sql`.
2. Copy `.env.example` to `.env` (repo root) and fill it in. `.env` is git-ignored. Never share it.
3. Gmail codes: turn on 2-Step Verification, create an app password at myaccount.google.com/apppasswords, and put it (no spaces) in `MAIL_PASSWORD`. Leave `MAIL_HOST` empty to print codes in the backend console instead.

4. "Ask the match": put a free Groq key in `AI_API_KEY` and, optionally, a free Gemini key in `AI_BACKUP_API_KEY`. Without keys only the common questions (score, run rate, wickets, top scorer and similar) work. Free limits are small and change, so check your provider's limits page.

## Run
Backend:

    cd backend
    .\mvnw.cmd spring-boot:run

Frontend (second terminal):

    cd frontend
    npm install
    npm run dev

Open http://localhost:5173. Health check: http://localhost:8080/api/health.

## API (so far)
| Endpoint | Who |
|---|---|
| `GET /api/health` | anyone |
| `POST /api/auth/signup`, `/login`, `/verify`, `/resend-confirmation` | anyone |
| `GET /api/auth/me` | logged in |
| `GET /api/matches`, `/api/matches/{id}`, `/api/matches/{id}/balls?since=` | anyone |
| `POST /api/matches/{id}/predictions` `{innings, over, bucket}` | logged in |
| `GET /api/matches/{id}/predictions/mine` | logged in |
| `GET /api/matches/{id}/leaderboard` | anyone |
| `POST /chat` (same as `/api/chat`) `{matchId, text}`: 201, 422 abusive, 429 too fast | logged in |
| `POST /api/matches/{id}/ask` `{question}` (live or completed) | logged in |
| `POST /api/history/load-more` (at most once a minute) | anyone |
| `GET /api/history/matches?query=&limit=&offset=`, `/api/history/matches/{id}`, `/api/history/matches/{id}/balls` | anyone |
| `/api/feed/status`, `/api/feed/history`, `/api/feed/sample`, `/api/feed/extras` | admin |
| `WS /ws?matchId=&since=` | anyone |

Over numbers are 1-based, the same in balls and predictions. Predictions lock when the first ball of the over is bowled (HTTP 409). Wrong bucket or over: 400.

## How the archive works
Every 5 minutes the backend asks Sportmonks for matches finished in the last 30 days and saves any it does not have yet, with every ball, in Supabase (`history_matches`, `history_balls`). A few matches are saved per round so the API allowance is protected, so the first fill can take a while. When a live match ends, a sync is also requested within about 90 seconds. Change the window and pace in `application.yml` (`history-days`, `history-batch`, `history-sync-ms`). Once saved, a match stays available even if Sportmonks no longer lists it, until the archive reaches 50 matches: then the oldest 10 are deleted and not downloaded again.

## Notes
- Balls are kept in memory, so a backend restart clears them. Storing them in Postgres is the next step, along with the always-live `demo` match, the admin `simulate` endpoint, chat, AI features and deployment.
- For the evaluators' automated tests, set `REQUIRE_EMAIL_CONFIRMATION=false` so signup returns a token straight away.
