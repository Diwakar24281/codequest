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

## 4. Render Web Service Deployment (Free Plan)

Use these exact settings when deploying the Spring Boot backend on Render's Free Web Service (`0.1 CPU`, `512 MB RAM`, Docker runtime):

- **Repository:** `Diwakar24281/codequest` (`main` branch)
- **Root Directory:** *(leave blank)*
- **Runtime:** `Docker`
- **Dockerfile Path:** `backend/Dockerfile`
- **Docker Build Context:** `backend`
- **Health Check Path:** `/actuator/health` (returns `{"status":"UP"}` without exposing secrets or details)
- **Port Binding:** Automatically binds to Render's `PORT` environment variable via `server.port: ${PORT:${SERVER_PORT:8080}}`.

### Required Render Environment Variables (Names Only)
Set these in the Render Dashboard (**Environment** tab) — never commit actual secrets:
- `SPRING_PROFILES_ACTIVE` = `prod`
- `DB_HOST` (TiDB Cloud Starter / external MySQL 8.0 host)
- `DB_PORT` (`4000` for TiDB Cloud Starter; `3306` for standard MySQL)
- `DB_NAME` (`codequest`)
- `DB_USERNAME`
- `DB_PASSWORD`
- `DB_SSL_MODE` (`VERIFY_IDENTITY` for TiDB Cloud Starter using Temurin 17's built-in root CAs, or `VERIFY_CA` with `DB_JDBC_EXTRA_PARAMS`)
- `JWT_SECRET` (minimum 32 random characters; startup fails safely if missing or shorter)
- `CORS_ALLOWED_ORIGINS` (your actual Cloudflare Pages URL, e.g., `https://<your-project>.pages.dev` — set after deploying Pages)

### TiDB Cloud Starter TLS & Network Access
- **Driver Compatibility (`mysql-connector-j:8.3.0` + Java 17):** Java 17's `KeyStore` does **not** natively support `"PEM"` as a `trustCertificateKeyStoreType`.
- **Recommended CA Verification Setup:** Upload your downloaded TiDB CA `.pem` file as a Render **Secret File** at `/etc/secrets/tidb-ca.pem` and set:
  - `DB_CA_CERT_PATH=/etc/secrets/tidb-ca.pem`
  - `DB_SSL_MODE=VERIFY_CA` (or `VERIFY_IDENTITY`)
  - On container startup, [docker-entrypoint.sh](file:///c:/codequest/backend/docker-entrypoint.sh) automatically converts `DB_CA_CERT_PATH` into a `PKCS12` truststore at `/tmp/tidb-truststore.p12` using Java 17's built-in `keytool` and wires `DB_JDBC_EXTRA_PARAMS`.
- **Network Access:** In TiDB Cloud Starter (`codequest-db`), add Render's outbound IPs to the cluster IP Access List (or `0.0.0.0/0` strictly paired with `VERIFY_CA`/`VERIFY_IDENTITY` TLS and a strong password, since Render Free uses dynamic outbound IPs).
- **Post-Deploy Verification:** Confirm Flyway `V1`–`V5` migration success and TiDB TLS handshake in Render's startup logs (not yet tested live from local dev).

### Optional Render Environment Variables
- `AI_PROVIDER` (`ollama` or `cloud`; if unconfigured/unreachable, AI endpoints fail safely without crashing)
- `OLLAMA_BASE_URL` / `OLLAMA_MODEL` (or `AI_CLOUD_BASE_URL`, `AI_CLOUD_API_KEY`, `AI_CLOUD_MODEL`)
- `SANDBOX_URL` and `SANDBOX_SHARED_SECRET` (only if you host the isolated Docker `code-sandbox` orchestrator separately on a Docker-capable VM)
- `ADMIN_BOOTSTRAP_EMAIL` and `ADMIN_BOOTSTRAP_PASSWORD` (optional initial admin creation on first boot; remove or leave blank after first login if desired)

### Render Free-Tier & Sandbox Limitations
- **External MySQL Required:** Render's container filesystem is ephemeral; never run MySQL or store uploaded media locally inside the Render container.
- **Cold Starts & Resources:** Free instances (`0.1 CPU`, `512 MB RAM`) spin down after 15 minutes of inactivity (~30–60s cold start). [backend/Dockerfile](file:///c:/codequest/backend/Dockerfile) uses `-Xms128m -Xmx288m -XX:MaxMetaspaceSize=112m -XX:+UseSerialGC` and `application-prod.yml` limits HikariCP (`DB_POOL_MAX=5`) to stay within 512 MB.
- **Sandbox Fail-Closed Policy:** Render Free does **not** provide Docker socket access or sibling containers, and no ₹0 no-credit-card PaaS grants privileged `/var/run/docker.sock` access. Unless a separate Docker-capable VM hosts `code-sandbox`, `POST /api/playground/run` safely returns **`HTTP 503 Service Unavailable`** with zero unsafe fallback.
- **AI Media Worker:** `workers/ai-media-worker/worker.py` is currently a skeleton; video/audio media transcoding is not active on Render Free. Text/URL/file-text Studio ingestion runs in-app via `StudioService` when an `AiProvider` is reachable.

### Health Verification, Troubleshooting & Recovery
- **Health Check:** Verify `GET https://<render-service>.onrender.com/actuator/health` returns `200 OK` with `{"status":"UP"}` and `GET /api/health` shows `database.status: "UP"`.
- **Common Startup Failures:**
  - `JWT_SECRET must be configured... at least 32 bytes`: Set a 32+ character `JWT_SECRET` in Render Environment.
  - `Access denied` or TLS/connection timeout: Verify TiDB `DB_HOST` (`gateway01.us-east-1.prod.aws.tidbcloud.com`), `DB_PORT` (`4000`), `DB_CA_CERT_PATH`, and TiDB IP Access List.
  - Browser CORS error: Ensure `CORS_ALLOWED_ORIGINS` matches your exact `https://<project>.pages.dev` origin (no trailing slash).
- **Restart & Recovery:** In Render Dashboard, use **Manual Deploy -> Restart** (or redeploy from `main`). Because Flyway (`V1`–`V5`) and TiDB are external, restarting Render preserves all database records; only `/tmp` and in-memory Caffeine/Bucket4j state reset.

## 5. Cloudflare Pages Frontend Deployment (₹0/month)

- **Repository:** `Diwakar24281/codequest` (`main` branch)
- **Framework Preset:** `None`
- **Build Command:** *(leave blank)*
- **Build Output Directory:** `frontend`
- **Root Directory:** *(leave blank)*

### Safe Deployment Order (Frontend URL -> CORS -> API URL)
1. Deploy `frontend` to Cloudflare Pages first to obtain your live `https://<project>.pages.dev` URL.
2. Set `CORS_ALLOWED_ORIGINS=https://<project>.pages.dev` in Render's Environment tab and deploy the Render backend.
3. Set `PROD_API_URL` in `frontend/assets/js/config.js` to your live Render URL (`https://<service>.onrender.com`) and push so Cloudflare Pages updates.

## 6. Database Backups
Use the non-destructive backup scripts with `DB_USERNAME` and `DB_PASSWORD` in your environment:
- Windows: `pwsh ./scripts/backup-mysql.ps1`
- Linux/macOS: `./scripts/backup-mysql.sh`
