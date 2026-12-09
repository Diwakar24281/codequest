# CodeQuest Architecture & Environments

## Profiles
CodeQuest is designed to run identically across local development, Oracle Cloud Always Free, or any card-free distributed cloud host using Spring Boot profiles and environment variables:

- `local`: Connects to local MySQL 8.0 and local Ollama (`http://localhost:11434`).
- `prod`: Reads all database, JWT, CORS, and AI provider settings strictly from environment variables. No secrets are stored in source control.

## Security Boundaries
- **No Code Execution in Spring Boot:** Untrusted student Python/Java code is routed to `workers/code-sandbox` over HTTP. The Docker socket is never mounted or exposed to Spring Boot.
- **No Large Media in MySQL:** Uploaded videos and generated audio/MP4s live in object storage (local disk in dev, Cloudflare R2 / Backblaze B2 in prod). MySQL stores only metadata, transcripts, and URLs.
- **Async AI/Media Processing:** Long-running tasks are queued in the `async_jobs` MySQL table and processed outside HTTP request threads.
