# CodeQuest Zero-Cost Cloud Deployment Guide

This guide describes how to deploy CodeQuest **independently of your laptop** on a **\$0/month** budget while keeping all security boundaries intact.

## 1. Recommended Topology (₹0/month)

| Component | Recommended Free Host | Notes |
| :--- | :--- | :--- |
| **Frontend (`frontend/`)** | **Cloudflare Pages** or **GitHub Pages** | Static HTML/CSS/JS; set `window.CODEQUEST_API_URL` or inject backend URL. |
| **MySQL 8.0** | **TiDB Cloud Serverless** (5 GB free, no card) or **Aiven MySQL** (1 GB free) | Flyway (`V1`–`V5`) runs automatically on backend boot. |
| **Backend + Sandbox + AI** | **Option A: Oracle Cloud (OCI) Always Free ARM VM** (4 OCPU, 24 GB RAM) | Best option: runs `docker compose up -d --build` (Spring Boot + `code-sandbox` + `codequest-runtime` + Ollama) 24/7 with no cold starts. |
| **Backend (PaaS alternative)** | **Option B: Render / Koyeb Free Web Service** | Restricted PaaS providers usually do **not** allow sibling Docker containers. In that case, `code-sandbox` stays disabled and `/api/playground/run` cleanly fails closed with `503 Service Unavailable`. |

## 2. Required Production Environment Variables
Never commit `.env` to Git. Set these in your host environment:
- `SPRING_PROFILES_ACTIVE=prod`
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`
- `JWT_SECRET` (minimum 32 random characters)
- `CORS_ALLOWED_ORIGINS` (your deployed frontend origin, e.g. `https://codequest.pages.dev`)
- `SANDBOX_URL=http://code-sandbox:9000`, `SANDBOX_SHARED_SECRET` (random secret shared only between `backend` and `code-sandbox`)
- `AI_PROVIDER=ollama` + `OLLAMA_BASE_URL` (or `AI_PROVIDER=cloud` once a free-tier cloud adapter is enabled)

## 3. Sandbox Runtime Build & Live Security Verification (Docker Host)
On the Docker host (e.g., OCI VM or local machine with Docker Desktop):
```bash
docker build -t codequest-runtime:latest ./workers/code-sandbox/runtime
docker compose up -d --build
python workers/code-sandbox/security_tests.py
python workers/code-sandbox/benchmark.py
```

## 4. Database Backups
Use the non-destructive backup scripts with `DB_USERNAME` and `DB_PASSWORD` in your environment:
- Windows: `pwsh ./scripts/backup-mysql.ps1`
- Linux/macOS: `./scripts/backup-mysql.sh`
