# Linkloom

Linkloom is a URL shortener and analytics workspace. Create shareable links with custom aliases, control when they redirect, and track daily activity across your workspace or for an individual link.

![Linkloom demo dashboard with link metrics, activity chart, and link library](docs/dashboard.png)

[Mobile dashboard preview](docs/mobile.png)

[Publish Linkloom with GitHub and Render](docs/launch.md)

## Run locally

You need Java 21, Maven 3.6.3+, and Node.js 22.12+.

Start the API from the project root.

    cd backend
    mvn spring-boot:run

Open a second terminal at the project root and start the frontend.

    cd frontend
    npm ci
    npm run dev

Open [Linkloom at localhost:5173](http://localhost:5173). Choose **Explore demo workspace** to open a seeded workspace, or **Create an account** to start with your own links. The demo account is shared within a local instance. It includes synthetic historical counts for four sample links. Local data is stored in `backend/data` by default.

API and short-link requests are proxied by Vite during development. Keep both terminals running. You can set `LINKLOOM_BACKEND` before launching Vite if the API runs on a different host port.

### Build a standalone JAR

From the project root, build the UI before packaging Spring Boot.

    npm --prefix frontend ci
    npm --prefix frontend run build
    mvn -B -f backend/pom.xml clean package
    java -jar backend/target/linkloom-1.0.0.jar

Open [localhost:8080](http://localhost:8080). The bundled UI and API run in a single Java process and bind to loopback by default.

### Docker and PostgreSQL

1. Copy `.env.example` to `.env` and set `POSTGRES_PASSWORD`.
2. Optionally set `DEMO_ENABLED=true` for a local walkthrough.
3. Run `docker compose up --build` from the project root and open [Linkloom at localhost:8080](http://localhost:8080).

The container serves the React build and Spring API from one origin. PostgreSQL data lives in a named Docker volume. Compose binds to loopback by default. The Render Blueprint provisions a public HTTPS service with open registration and request throttling. The hosted app connects to Neon PostgreSQL over TLS. Follow the [launch guide](docs/launch.md) for GitHub setup and a hosted smoke test.

## Demo in two minutes

1. Create a link to `https://example.com/` with a custom alias.
2. Copy and open the short URL. Return to the workspace to refresh the click count.
3. Open the link details to switch between the 7-day and 30-day chart or download its QR code.
4. Pause the link and open the short URL again. The API returns `410 Gone`. Resume it and open it again.
5. Create a second account and verify the first account’s links stay outside that workspace.

## Architecture

| Layer | Implementation |
| --- | --- |
| Web | React, Vite, responsive dashboard, and client-generated QR codes |
| API | Spring Boot REST, Bean Validation, and structured error responses |
| Identity | Spring Security, BCrypt password hashes, HTTP-only session cookies, and CSRF protection for state changes |
| Persistence | Spring JDBC and Flyway, with H2 for local development and PostgreSQL for the Docker setup |
| Analytics | Lifetime counter and per-link UTC day buckets, updated in the same redirect transaction |
| Verification | MockMvc integration tests and a GitHub Actions workflow configured for H2, PostgreSQL, and the frontend build |

A public `GET /r/{code}` locks the link row, checks whether it is active, updates both counters, and returns a `302` with `Cache-Control: no-store`. The transaction serializes concurrent redirects to the same code, including the first redirect of a new UTC day. `HEAD` requests resolve the link without raising its count. The database primary key arbitrates simultaneous alias creation. The API returns `409` for an occupied custom alias and retries generated codes when needed.

Signed-in API queries scope records to the session account. The public redirect exposes only its HTTP response. Analytics count successful GET redirects, including repeat visits and automated clients. Linkloom stores daily counts without storing visitor IP addresses, user agents, or cookies for visitor tracking.

### HTTP endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/session` | Session state and CSRF token |
| POST | `/api/register` | Create an account |
| POST | `/api/login` | Establish a session with form fields `email` and `password` |
| POST | `/api/logout` | End the current session |
| GET | `/api/dashboard` | Workspace counts, chart data, and a filtered, paged link list |
| POST | `/api/links` | Create a link with optional alias and expiration |
| PATCH | `/api/links/{code}` | Update title, enabled state, or expiration |
| GET | `/api/links/{code}/analytics` | Link details with 7-day or 30-day activity |
| GET / HEAD | `/r/{code}` | Redirect to an active destination |
| GET | `/api/health` | Application health endpoint |

Send the session token in `X-CSRF-TOKEN` with POST and PATCH requests. Fetch a fresh token after signing in or signing out. The dashboard accepts `q`, `status`, `page`, and `days`. Analytics accept `days=7` or `days=30`.

## Verify

    mvn -B -f backend/pom.xml test
    npm --prefix frontend ci
    npm --prefix frontend run build

The API tests cover authentication, CSRF, ownership, duplicate aliases, destination validation, auto-generated aliases, expiration, pause and resume, and concurrent redirect counting. To run the same tests against a fresh PostgreSQL test database, supply `TEST_DATABASE_URL`, `TEST_DATABASE_USER`, and `TEST_DATABASE_PASSWORD`.

[Résumé bullets and interview notes](docs/portfolio.md)

The React and Spring Boot pairing was inspired by the [EmbarkX URL shortener course project](https://github.com/EmbarkXOfficial/url-shortener-project). Linkloom has its own implementation and interface.
