# CSV Lighthouse Team Edition

A small web app where a team works on lead lists (CSV files) together.
Users register, create a workspace, invite teammates with a code, upload a CSV, and everyone edits the **same file on the server**: tag leads (Hot / Follow-up / Disqualified), mark links visited, batch-open links, clean data (duplicates, tracking links, domains, find & replace) and export. Changes by one member show up for the others within 5 seconds.

| | Link |
|---|---|
| Live app (Netlify) | _add your URL here_ |
| API (Render) | _add your URL here_ , docs at `/swagger-ui.html` |
| Grafana (local) | http://localhost:3000 |

## Run it locally

Frontend (in another terminal):
```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```

## Hotkeys
- `1` Hot, `2` Follow-up, `3` Disqualified, `0` clear
- `V` visited, `O` open link, `D` drawer, `Enter` edit
