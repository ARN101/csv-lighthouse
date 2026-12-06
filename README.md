# CSV Lighthouse Team Edition

A small web app where a team works on lead lists (CSV files) together.
Users register, create a workspace, invite teammates with a code, upload a CSV, and everyone edits the **same file on the server**: tag leads (Hot / Follow-up / Disqualified), mark links visited, batch-open links, clean data (duplicates, tracking links, domains, find & replace) and export. Changes by one member show up for the others within 5 seconds.

> Software Engineering & Project Management lab project.

| | Link |
|---|---|
| Live app (Netlify) | _add your URL here_ |
| API (Render) | _add your URL here_ , docs at `/swagger-ui.html` |
| Grafana (local) | http://localhost:3000 |

## Architecture

```mermaid
flowchart LR
  B[Browser<br/>Vite + vanilla JS<br/>Netlify] -- "HTTPS + JSON<br/>Bearer JWT" --> A[Spring Boot REST API<br/>Docker on Render]
  A --> D[(PostgreSQL<br/>Neon / Docker)]
  P[Prometheus] -- "scrapes /actuator/prometheus" --> A
  G[Grafana] --> P
  B -. "polls /rows/changes every 5 s" .-> A
```

Why two hosts? Netlify only serves static sites, it cannot run a Spring Boot server. So the **frontend is on Netlify** and the **backend container is on Render**, with the database on Neon.

**Collaboration without WebSockets.** The open file asks `GET /api/files/{id}/rows/changes?since=...` every 5 seconds. The server returns rows changed after that time (by anyone) and the ids of deleted rows. The client merges them and redraws only the visible rows.
**Conflicts.** Every row has a `version`. An edit carries the version it started from. If someone saved first, the server answers **409** with the current row; the client replaces its copy and shows "Updated by Bob, your edit was not saved".

## Run it locally

You need Docker. Copy the env file and start everything:

```powershell
copy .env.example .env      # then edit the passwords and JWT_SECRET
docker compose up --build
```

| Service | URL |
|---|---|
| API + Swagger | http://localhost:8080/swagger-ui.html |
| Prometheus | http://localhost:9090 |
| Grafana (user `admin`) | http://localhost:3000 , dashboard **CSV Lighthouse Team** |

Frontend (in another terminal):

```powershell
cd frontend
copy .env.example .env      # VITE_API_URL=http://localhost:8080
npm install
npm run dev                 # http://localhost:5173
```

Try it with `sample-data/sample-leads.csv`.

Without Docker you need JDK 21, Maven and a PostgreSQL database; set `DATABASE_URL` (JDBC format), `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `JWT_SECRET` and run `mvn spring-boot:run` in `backend/`.

## Features

- Accounts (BCrypt + JWT), workspaces, invite codes, owner / member roles
- CSV upload (max 10 MB, 50,000 rows), stored as rows in PostgreSQL (`jsonb`)
- Lead table: virtual scrolling (20,000 rows tested), inline edit, add / delete row and column, column resize and double-click auto-fit, wrap text, search, sort, filter pills (No website, No email, Unvisited, Hot), detail drawer with previous / next, copy buttons, undo (Ctrl+Z)
- Hotkeys: `1` Hot, `2` Follow-up, `3` Disqualified, `0` clear, `V` visited, `O` open link, `D` drawer, `Enter` edit, arrows move
- Selection with bulk actions, batch link opener, "Resume where I left off" (saved per user and file)
- Server-side cleaning: duplicates (by domain, company or email), strip tracking parameters, extract domain, find & replace
- Export all / unvisited / selected / current view, UTF-8 BOM, formula-injection guard
- Activity feed per workspace
- Prometheus metrics and a provisioned Grafana dashboard
- New UI theme (light and dark, WCAG-minded, works from 375 px width)

## Design patterns (each one is used in the code)

| Pattern | Where |
|---|---|
| Strategy | `DuplicateKeyStrategy` (`DomainKeyStrategy`, `CompanyKeyStrategy`, `EmailKeyStrategy`) and `RowFilter` (`AllRowsFilter`, `UnvisitedFilter`, `SelectedFilter`, `SearchFilter`) |
| Factory | `DuplicateStrategyFactory.of(DuplicateKey)`; Spring injects all strategies |
| Adapter | `CsvParser` interface, `CommonsCsvParserAdapter` wraps Apache Commons CSV; frontend `api/client.js` wraps `fetch` |
| Observer | services publish `ActivityEvent`, `ActivityEventListener` saves it and counts it; frontend `utils/bus.js` connects table, drawer and toolbar |
| Builder | `ActivityEvent.builder()`, `ApiError.builder()` |
| Repository | Spring Data JPA repositories |
| Facade | `CleaningService`: one method per cleaning action over strategies, transformers and repositories |

## SOLID

| Principle | Example |
|---|---|
| Single responsibility | `JwtService` only handles tokens, `CsvParser` only parses, `MembershipGuard` only checks membership, controllers only map HTTP to service calls |
| Open / closed | a new duplicate rule or export filter is a new class, nothing existing changes |
| Liskov | every `DuplicateKeyStrategy` handles null and blank cells uniformly |
| Interface segregation | small interfaces: `CsvParser`, `CsvWriter`, `RowTransformer`, `RowFilter` |
| Dependency inversion | services depend on interfaces (`CsvParser`, `LeadRowBatchInserter`, repositories, `ApplicationEventPublisher`) injected by constructor |

Layering: controller -> service (interface + implementation) -> repository. Controllers only use DTOs, never entities.

More diagrams (class diagram of the patterns, database schema) are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## REST API

Browse it at `/swagger-ui.html`. Short overview:

- `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`
- `GET/POST /api/workspaces`, `GET /api/workspaces/{id}`, `POST /api/workspaces/join`, `POST /api/workspaces/{id}/invite-code`, `DELETE /api/workspaces/{id}/members/{userId}`, `GET /api/workspaces/{id}/activity`
- `GET/POST /api/workspaces/{id}/files`, `GET/PATCH/DELETE /api/files/{id}`, `GET /api/files/{id}/export`, `GET/PUT /api/files/{id}/progress`
- `POST /api/files/{id}/columns`, `DELETE /api/files/{id}/columns/{name}`
- `GET/POST /api/files/{id}/rows`, `GET /api/files/{id}/rows/changes?since=`, `PATCH /api/rows/{id}`, `POST /api/files/{id}/rows/bulk`
- `POST /api/files/{id}/clean/{duplicates/scan | duplicates/purge | strip-tracking | extract-domain | find-replace}`

Errors always look like `{ "status", "error", "message", "path", "timestamp" }` (a 409 on a row also has `current`).

## Security

BCrypt passwords, JWT (HS256, 24 h) from `JWT_SECRET`, CORS limited to the Netlify URL and `localhost:5173`, membership check on every workspace / file / row request (non-members get 403), validation on every request body, upload limits, formula-injection guard on export, all cell values HTML-escaped in the browser, external links use `rel="noopener noreferrer"`. No secrets in the repo: use `.env` (see `.env.example`).

## Tests

Run the full suites (GitHub Actions runs both on every PR along with a Docker build and commitlint check):

- **Backend** (requires JDK 21 and Docker for Testcontainers PostgreSQL):

  ```bash
  cd backend
  mvn -B verify
  ```

  Includes unit tests (cleaning, duplicate strategies, CSV parsing/export, auth/JWT, services, metrics), `@WebMvcTest` controller slice tests (`AuthControllerTest`, `WorkspaceControllerTest`, `FileAndRowControllerTest`), and PostgreSQL integration tests (`LeadRowRepositoryTest` and end-to-end `FullFlowIntegrationTest`). `mvn verify` also enforces the JaCoCo 70% minimum line coverage check.

- **Frontend** (Vitest + production bundle check):

  ```bash
  cd frontend
  npm ci
  npm test
  npm run build
  ```

## Deploy and project rules

Step by step for Render, Neon, Netlify, GitHub branch protection and the Projects board: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).
Contribution rules (branches, Conventional Commits, PRs): [CONTRIBUTING.md](CONTRIBUTING.md).
Demo script for the viva: [docs/DEMO.md](docs/DEMO.md).

## Repository layout

```text
backend/      Spring Boot API (Dockerfile, pom.xml, src/main)
frontend/     Vite + vanilla JS app (netlify.toml)
monitoring/   prometheus.yml and the Grafana provisioning + dashboard
sample-data/  a small CSV to try the app
.github/      PR template
docker-compose.yml   postgres + backend + prometheus + grafana
```
