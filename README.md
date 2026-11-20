# CSV Lighthouse Team Edition

A web app for teams to review and clean CSV lead lists together without overwriting each other's edits.

## Stack
- Backend: Spring Boot 3 (Java 21), Spring Data JPA, Flyway, PostgreSQL
- Frontend: Vite + vanilla JS
- Monitoring: Prometheus + Grafana

## Local setup
1. Copy `.env.example` to `.env`
2. Start database and backend with `docker compose up --build`
3. Start frontend:
```bash
cd frontend
npm install
npm run dev
```

## Planned endpoints
- `/api/auth/register`
- `/api/auth/login`
- `/api/workspaces`
- `/api/files/{id}/rows`
