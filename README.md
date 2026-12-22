# Krikbuzz Live

React (Vite) front end and Spring Boot back end showing **live cricket data** from the Sportmonks Cricket API.
PostgreSQL and real auth come in Task 3.

## Requirements
- JDK 25 with `JAVA_HOME` set. Node.js 20.19+ and npm.
- The backend uses the Maven Wrapper, so a separate Maven install is not needed.

## Your API key
The key lives in `.env` at the repo root (git-ignored). `.env.example` shows the format:

    SPORTMONKS_TOKEN=your-token

The backend reads it on start-up. The browser never sees it. If the key was ever shared or posted somewhere, generate a new one in your Sportmonks dashboard and update `.env`.

## Run (Windows PowerShell)
Backend (terminal 1, from the repo root):

    $env:JAVA_HOME = "$env:LOCALAPPDATA\jdks\jdk-25.0.2"
    $env:Path = "$env:JAVA_HOME\bin;$env:Path"
    Set-Location .\backend
    .\mvnw.cmd spring-boot:run

Frontend (terminal 2):

    Set-Location .\frontend
    npm ci
    npm run dev

Open http://localhost:5173. Health check: http://localhost:8080/api/health.

## How live data flows
1. The backend asks Sportmonks for live matches every 10 seconds and for each live match's deliveries every 5 seconds. One poll serves every fan, so API usage does not grow with users.
2. New deliveries get an increasing `seq` and are pushed over the WebSocket at `/ws?matchId=&since=`.
3. The page loads `/api/matches/{id}/balls?since=0`, then follows the WebSocket. After a drop it reconnects with its last `seq` and the server replays every missed ball in order.
4. When no match is live, the home page says so for that day.

## Useful URLs while testing
| URL | Shows |
|---|---|
| `/api/matches` | Live matches (503 with a message if the key is missing or rejected) |
| `/api/feed/status` | Last poll times, API calls, last error |
| `/api/feed/sample` | First three raw ball objects from Sportmonks, to check field names |

## Notes
- Sportmonks updates within seconds, not milliseconds. The "within 1 second" target applies to our WebSocket after we receive each ball.
- Balls are kept in memory for now and cleared on restart. Task 3 stores them in PostgreSQL.
- Predictions are scored in the browser for now. Chat and Ask are also local until Task 3 adds the server endpoints.
- The brief's always-live `demo` match is removed on request. Add a simulator back before submission if the evaluators' tests need it.
