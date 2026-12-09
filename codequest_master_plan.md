# CodeQuest — Master Project Architecture & Product Plan

> [!NOTE]
> **Planning Phase Only:** Per project rules, this document completes all 10 planning deliverables before any application code is written. Every technical choice is explained in beginner-friendly language, uses free/open-source tools, and accounts for real-world free-tier limits without removing any of the 11 finalized features.

---

## 1. Complete Application Sitemap

CodeQuest is organized into four clear zones: **Public Marketing & Auth**, **Student Learning Portal**, **AI Creation & Practice**, and **Admin CMS**.

```text
CodeQuest (/)
├── Public & Authentication
│   ├── /                          Landing Page (Features, Python/Java Tracks, Live Demo Preview)
│   ├── /login                     Student & Admin Sign-In
│   ├── /register                  Account Creation + Initial Skill Assessment Opt-In
│   └── /forgot-password           Email/Token Password Reset
│
├── Student Portal (/app)
│   ├── /app/dashboard             Student Progress Dashboard (XP, Streak, Next Recommended Step)
│   ├── /app/onboarding            Skill Placement Quiz (Beginner / Intermediate / Advanced)
│   ├── /app/courses               Course Catalog (Python Track, Java Track, Difficulty Filters)
│   ├── /app/courses/:id           Course Overview (Modules, Levels, Completion %, Prerequisites)
│   ├── /app/lessons/:id           Lesson Player (AI Instructor Stage + Visuals + Notes + References)
│   ├── /app/assessments/:id       Level Quiz & Coding Assessment Runner
│   ├── /app/studio                AI Learning Studio (Upload Video / YouTube URL / Paste Text)
│   ├── /app/studio/library        My Generated Lessons (Job Status, Notes, Videos, Quizzes, Sources)
│   ├── /app/playground            Python & Java Coding Playground (Editor, Stdin/Stdout, Challenges)
│   ├── /app/tutor                 AI Tutor Hub (Follow-up Q&A Threads linked to Lessons/Code)
│   ├── /app/leaderboard           Global & Weekly Leaderboards, Badges, Level Progression
│   └── /app/profile               Account Settings, Track Preferences, Export Progress
│
└── Admin Portal (/admin)
    ├── /admin/dashboard           Platform Health, Active Learners, AI Job Queue & Quota Monitor
    ├── /admin/courses             Course, Module, Level & Lesson CRUD Manager
    ├── /admin/assessments         Quiz Question Bank & Coding Challenge Test-Case Editor
    ├── /admin/users               Student Roster, Role Management, Moderation
    └── /admin/jobs                Async AI/Video Job Inspector (Retry, Logs, Storage Cleanup)
```

---

## 2. Student & Admin User Journeys

### 2.1 Student Journey: Onboarding to Mastery
1. **Sign Up & Placement:** Student registers at `/register`, picks a primary language (**Python** or **Java**), and optionally takes a 5-question placement check at `/app/onboarding`. The adaptive engine sets their starting level (*Beginner*, *Intermediate*, or *Advanced*).
2. **Dashboard & Adaptive Guidance:** On `/app/dashboard`, the student sees their current **XP, Level, Daily Streak**, and a **"Recommended Next Step"** card (e.g., *"You scored 60% on Loops — try the Java For-Loop Visual Lesson next"*).
3. **Guided Learning + AI Instructor:** Clicking a lesson opens `/app/lessons/:id`. The **AI Instructor** (lip-synced avatar + animated visual whiteboard) walks through concepts step by step. The student can pause at any second and ask a follow-up question in the docked **AI Tutor** drawer.
4. **Hands-On Practice:** After the lesson, the student practices in the **Coding Playground** (`/app/playground`) with real Python/Java execution, or takes a **Level Assessment** (`/app/assessments/:id`) to earn XP, unlock badges, and climb the **Leaderboard**.
5. **Self-Directed Learning in AI Learning Studio:** The student visits `/app/studio`, pastes a YouTube tutorial URL, uploads a lecture `.mp4`, or pastes textbook notes. An asynchronous background job transcribes/chunks the input and generates:
   - An **AI-narrated visual video lesson**
   - Structured **study notes** & **visual diagrams**
   - **Quizzes, flashcards, and coding challenges**
   - Clickable **Source References** (e.g., `[Source: 04:12–04:50]` or `[Paragraph 2]`) so the student can verify every generated claim against the original material.

### 2.2 Admin Journey: Content & System Operations
1. **Course Authoring:** Admin logs into `/admin/courses` to create or reorder Courses, Levels, Lessons, and Coding Challenges (with hidden test cases for automated grading).
2. **AI Queue & Quota Monitoring:** On `/admin/dashboard` and `/admin/jobs`, the admin monitors queued/running/failed AI Studio jobs, sees free-tier LLM/storage usage, retries failed jobs, and purges expired temporary uploaded videos to stay within zero-cost storage limits.
3. **Community & User Management:** Admin reviews reported AI responses, manages student/admin roles, and awards or resets badges if needed.

---

## 3. UI/UX Design Plan

- **Design Philosophy:** *Focused, Gamified Clarity* — dark-mode-first developer aesthetic (`#0F172A` slate background, `#1E293B` cards) with a clean high-contrast light mode toggle.
- **Color System:**
  - **Primary Accent:** Electric Indigo (`#6366F1`) for primary CTAs and active navigation.
  - **Python Track Accent:** Amber/Blue (`#3B82F6` / `#F59E0B`).
  - **Java Track Accent:** Coral Orange (`#F97316`).
  - **Gamification:** Emerald (`#10B981`) for XP/Streaks, Gold (`#EAB308`) for Badges/Ranks.
- **Typography:** `Inter` for UI/reading, `JetBrains Mono` for all code editors, terminal output, and inline snippets.
- **Beginner-Friendly UX Safeguards:**
  - **Split-Screen Learning:** Never force beginners to switch tabs while coding — lessons and playground sit side-by-side on desktop (and tabbed on mobile).
  - **Non-Blocking Progress:** Long AI Studio jobs show a persistent toast/progress tracker (`Queued -> Transcribing -> Generating Notes -> Rendering Lesson`) so students can keep coding while their lesson builds.
  - **Source Transparency:** Every AI-generated quiz or note displays a subtle pill badge (`Ref: 02:14`) that jumps to or highlights the exact source excerpt.

---

## 4. Dashboard & Major Screen Wireframe Descriptions

### 4.1 Student Progress Dashboard (`/app/dashboard`)
- **Top Bar:** CodeQuest logo, language switcher (`Python` / `Java`), Streak flame (`🔥 7 Days`), XP pill (`1,450 XP • Lv 6`), Notification bell, Profile avatar.
- **Left Sidebar:** Collapsible navigation (Dashboard, Guided Journey, AI Studio, Playground, AI Tutor, Leaderboard).
- **Main Grid (3 Rows):**
  - *Hero Banner:* "Continue Learning" card with current course progress bar, next lesson thumbnail, and **"Resume with AI Instructor"** button.
  - *Adaptive Recommendations Row:* 2–3 smart cards explaining *why* each item is recommended (e.g., *"Weakness detected: Exception Handling — 10-min refresher"*).
  - *Stats & Activity Row:* Weekly XP bar chart (Chart.js), recent earned Badges, and Mini Leaderboard (Top 3 + user's current rank).

### 4.2 Lesson Player & AI Instructor (`/app/lessons/:id`)
- **Left/Center Stage (65% width):**
  - **AI Instructor Canvas:** Animated visual whiteboard (code highlighting, memory/variable diagrams, flow animations) paired with a docked **Realistic AI Instructor Avatar** in the bottom-right corner with synchronized lip movement and audio playback controls (`Play/Pause`, `0.75x–1.5x`, `Captions`).
  - **Below Stage Tabs:** `Study Notes` | `Visual Summary` | `Source References` | `Quick Quiz`.
- **Right Docked Panel (35% width):**
  - Toggleable between **Ask AI Tutor** (context-aware chat that already knows the current lesson timestamp/code) and **Try It Live** (mini embedded code runner).

### 4.3 AI Learning Studio (`/app/studio`)
- **Input Selector Card:** 3 tabs — `YouTube URL`, `Upload Video (.mp4/.webm)`, `Paste Text / Notes`.
- **Generation Options:** Target Language (`Python` / `Java`), Difficulty (`Beginner` / `Intermediate` / `Advanced`), Outputs to generate (checkboxes: Video Lesson, Study Notes, Visuals, Quiz, Coding Challenge).
- **Live Job Tracker & Library:** Cards showing processing stages (`Transcribing 40%...`) and completed Studio Packs with clickable `[Source]` citations.

### 4.4 Python & Java Coding Playground (`/app/playground`)
- **Top Toolbar:** Language selector (`Python 3.11` / `Java 17`), Challenge selector or "Free Sandbox", `Run Code (Ctrl+Enter)`, `Submit Solution`, `Ask AI Tutor for Hint`.
- **Split Pane:** Left = Problem prompt + expected I/O + test case status; Right Top = Code editor with syntax highlighting & line numbers; Right Bottom = Console `stdin` input & `stdout/stderr` output + execution time/memory badge.

### 4.5 Admin Dashboard (`/admin/dashboard`)
- **KPI Strip:** Total Students, Active Today, Courses Published, Pending/Failed AI Jobs, Free-Tier Storage Used (`e.g. 1.2 GB / 10 GB`).
- **Two-Column Body:** Left = Live Async Job Queue table with `Inspect` / `Retry` / `Cancel` actions; Right = Course engagement & pass-rate chart + Quick Content Actions (`+ New Course`, `+ New Challenge`).

---

## 5. System Architecture Diagram

```mermaid
flowchart TB
    subgraph Client["Frontend (HTML / CSS / Vanilla JS + Fetch API)"]
        UI["Student & Admin Web UI"]
        Avatar["Client AI Instructor Stage (Canvas/WebGL + Audio Sync)"]
        Editor["CodeMirror Playground Editor"]
    end

    subgraph Edge["Zero-Cost Static & Media Hosting"]
        CF["Cloudflare Pages / GitHub Pages (Static Frontend)"]
        R2["Cloudflare R2 / Backblaze B2 (Uploaded Videos & Generated Media)"]
    end

    subgraph Core["Main Backend (Java 17 + Spring Boot)"]
        API["REST API Controllers + JWT Security"]
        Services["Core Services (Courses, XP/Gamification, Adaptive Engine, Job Orchestrator)"]
        JPA["Spring Data JPA / Hibernate"]
    end

    subgraph DB["Relational Database"]
        MySQL[("MySQL 8.0 (Users, Courses, Progress, Jobs, Citations)")]
    end

    subgraph IsolatedWorkers["Isolated Background & Sandbox Services"]
        AIWorker["Async AI & Media Worker (Python: yt-dlp, faster-whisper, Piper TTS, FFmpeg)"]
        Sandbox["Isolated Code Execution Sandbox (Docker / Piston / nsjail: no network, CPU/RAM capped)"]
    end

    subgraph FreeAI["Free-Tier / Open-Source LLM Layer"]
        LLMRouter["Provider Abstraction (Gemini Free Tier / Groq Free Tier / Ollama Open-Weights)"]
    end

    UI -->|"HTTPS / Fetch API"| API
    CF -->|"Serves Static Assets"| UI
    API --> Services
    Services --> JPA
    JPA --> MySQL
    Services -->|"Enqueue Job (DB Row)"| MySQL
    Services -->|"Execute Untrusted Code (HTTP)"| Sandbox
    AIWorker -->|"Poll / Claim Jobs"| API
    AIWorker -->|"Read/Write Media"| R2
    AIWorker -->|"Generate Notes/Quizzes/Scripts"| LLMRouter
    Services -->|"AI Tutor Chat"| LLMRouter
    Avatar -->|"Stream Audio + Timeline JSON / MP4"| R2
```

### Beginner-Friendly Explanation of Key Architectural Decisions
1. **Why separate the Code Execution Sandbox from Spring Boot?**
   If a student writes an infinite loop (`while True:`) or malicious file-reading code in the playground, running it inside Spring Boot would crash the entire website for everyone. By isolating code execution in a separate container with **no internet access, strict memory caps, and a 5-second timeout**, a bad script only affects that single temporary sandbox.
2. **Why run AI & Video Processing as Asynchronous Jobs?**
   Transcribing a 10-minute video or generating an audio-narrated lesson takes 15–60 seconds. Web browsers time out if an HTTP request takes too long. Instead, Spring Boot immediately saves a job in MySQL (`status = QUEUED`) and returns a `jobId`. The background worker processes it and updates the progress, while the browser checks in every few seconds.
3. **Why a Client-Side AI Instructor Stage + FFmpeg Export?**
   Rendering photorealistic 3D video on a server requires expensive GPUs (\$100+/month). By having the server generate **free open-source neural voice audio + word timestamps + animation instructions**, the browser can animate a realistic lip-synced instructor and whiteboard smoothly at **zero server GPU cost**, while still allowing FFmpeg to stitch downloadable MP4 lessons when requested.

---

## 6. Detailed Database Entity Relationship Design (MySQL)

```mermaid
erDiagram
    USERS ||--o{ USER_PROGRESS : tracks
    USERS ||--o{ XP_TRANSACTIONS : earns
    USERS ||--o{ USER_BADGES : unlocks
    USERS ||--o{ STUDIO_SOURCES : uploads
    USERS ||--o{ TUTOR_CONVERSATIONS : starts
    USERS ||--o{ CODE_SUBMISSIONS : submits

    COURSES ||--o{ LEVELS : contains
    LEVELS ||--o{ LESSONS : contains
    LEVELS ||--o{ ASSESSMENTS : has
    ASSESSMENTS ||--o{ QUESTIONS : includes

    STUDIO_SOURCES ||--o{ ASYNC_JOBS : triggers
    STUDIO_SOURCES ||--o{ GENERATED_MATERIALS : produces
    GENERATED_MATERIALS ||--o{ SOURCE_REFERENCES : cites

    TUTOR_CONVERSATIONS ||--o{ TUTOR_MESSAGES : contains
    BADGES ||--o{ USER_BADGES : awarded_in

    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        enum role "STUDENT, ADMIN"
        enum preferred_lang "PYTHON, JAVA"
        enum skill_tier "BEGINNER, INTERMEDIATE, ADVANCED"
        int total_xp
        int current_level
        int current_streak
        date last_active_date
        timestamp created_at
    }

    COURSES {
        bigint id PK
        varchar title
        text description
        enum language "PYTHON, JAVA"
        enum difficulty "BEGINNER, INTERMEDIATE, ADVANCED"
        boolean is_published
        int sort_order
    }

    LEVELS {
        bigint id PK
        bigint course_id FK
        varchar title
        int level_number
        int xp_reward
    }

    LESSONS {
        bigint id PK
        bigint level_id FK
        varchar title
        longtext markdown_content
        json instructor_timeline_json
        varchar audio_url
        int duration_seconds
        int sort_order
    }

    ASSESSMENTS {
        bigint id PK
        bigint level_id FK
        varchar title
        enum type "QUIZ, CODING_CHALLENGE"
        int passing_score
        int xp_reward
    }

    QUESTIONS {
        bigint id PK
        bigint assessment_id FK
        enum question_type "MCQ, SHORT_ANSWER, CODE"
        text prompt
        json options_json
        text correct_answer
        json test_cases_json
        text explanation
    }

    USER_PROGRESS {
        bigint id PK
        bigint user_id FK
        bigint lesson_id FK
        bigint assessment_id FK
        enum status "NOT_STARTED, IN_PROGRESS, COMPLETED"
        int best_score
        timestamp completed_at
    }

    XP_TRANSACTIONS {
        bigint id PK
        bigint user_id FK
        int amount
        varchar reason
        timestamp created_at
    }

    BADGES {
        bigint id PK
        varchar code UK
        varchar name
        varchar description
        varchar icon_url
    }

    USER_BADGES {
        bigint id PK
        bigint user_id FK
        bigint badge_id FK
        timestamp earned_at
    }

    STUDIO_SOURCES {
        bigint id PK
        bigint user_id FK
        enum source_type "VIDEO_UPLOAD, YOUTUBE_URL, PASTED_TEXT"
        varchar original_url_or_path
        varchar title
        longtext extracted_transcript_json
        timestamp created_at
    }

    ASYNC_JOBS {
        bigint id PK
        bigint source_id FK
        enum job_type "TRANSCRIBE, GENERATE_STUDY_PACK, RENDER_VIDEO"
        enum status "QUEUED, PROCESSING, COMPLETED, FAILED"
        int progress_percent
        text error_message
        timestamp updated_at
    }

    GENERATED_MATERIALS {
        bigint id PK
        bigint source_id FK
        enum material_type "VIDEO_LESSON, STUDY_NOTES, VISUAL_DIAGRAM, QUIZ, CHALLENGE"
        varchar title
        longtext content_json
        varchar media_url
        timestamp created_at
    }

    SOURCE_REFERENCES {
        bigint id PK
        bigint material_id FK
        varchar section_label
        varchar citation_span "e.g. 02:15-03:05 or Para 4"
        text excerpt_text
    }

    TUTOR_CONVERSATIONS {
        bigint id PK
        bigint user_id FK
        bigint lesson_id FK
        bigint material_id FK
        varchar title
        timestamp created_at
    }

    TUTOR_MESSAGES {
        bigint id PK
        bigint conversation_id FK
        enum sender "USER, AI_TUTOR"
        longtext message_text
        text code_context
        timestamp created_at
    }

    CODE_SUBMISSIONS {
        bigint id PK
        bigint user_id FK
        bigint question_id FK
        enum language "PYTHON, JAVA"
        longtext source_code
        text stdout
        text stderr
        boolean passed
        int execution_ms
        timestamp created_at
    }
```

---

## 7. Final Project Folder Structure

```text
codequest/
├── frontend/                          # Static HTML/CSS/JS (Deployable to Cloudflare/GitHub Pages)
│   ├── index.html                     # Landing page
│   ├── login.html
│   ├── register.html
│   ├── app/
│   │   ├── dashboard.html
│   │   ├── courses.html
│   │   ├── lesson.html
│   │   ├── studio.html
│   │   ├── playground.html
│   │   ├── tutor.html
│   │   └── leaderboard.html
│   ├── admin/
│   │   ├── dashboard.html
│   │   ├── courses.html
│   │   └── jobs.html
│   └── assets/
│       ├── css/ (tokens.css, layout.css, components.css)
│       ├── js/  (api.js, auth.js, instructor-stage.js, playground.js, studio.js, charts.js)
│       └── avatars/ (open-source 2D/3D instructor assets)
│
├── backend/                           # Java 17 + Spring Boot 3.x (REST API + JPA)
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/codequest/
│       │   ├── CodeQuestApplication.java
│       │   ├── config/                # Security (JWT), CORS, Async, Storage config
│       │   ├── controller/            # Auth, Course, Lesson, Studio, Playground, Tutor, Gamification, Admin
│       │   ├── dto/                   # Request/Response records
│       │   ├── entity/                # JPA Entities matching MySQL ERD
│       │   ├── repository/            # Spring Data JPA Repositories
│       │   ├── service/               # Business logic, Adaptive Engine, AI Provider Router
│       │   └── exception/             # Global error handler
│       └── resources/
│           ├── application.yml
│           └── db/migration/          # Flyway SQL migrations (V1__init.sql, etc.)
│
├── workers/
│   ├── ai-media-worker/               # Python Async Worker (yt-dlp, faster-whisper, Piper TTS, FFmpeg)
│   │   ├── Dockerfile
│   │   ├── requirements.txt
│   │   ├── worker.py                  # Polls/claims ASYNC_JOBS via internal API
│   │   ├── transcriber.py             # Whisper & YouTube transcript extraction + timestamps
│   │   ├── tts_and_video.py           # Piper/Edge-TTS + FFmpeg lesson assembly
│   │   └── llm_client.py              # Free-tier Gemini/Groq/Ollama prompt pipelines + citations
│   │
│   └── code-sandbox/                  # Isolated Python & Java Code Runner
│       ├── Dockerfile                 # Multi-stage with Python 3.11 + OpenJDK 17 + non-root user
│       ├── server.py                  # Lightweight HTTP runner enforcing timeouts & ulimits
│       └── seccomp-profile.json
│
├── docker-compose.yml                 # Local full-stack orchestration (MySQL, Spring Boot, Workers)
└── docs/                              # Architecture & API documentation
```

---

## 8. Technology & Dependency Recommendations (100% Free & Open-Source)

| Layer | Recommended Tech | Why It Fits & Free-Tier Advantage |
| :--- | :--- | :--- |
| **Frontend** | HTML5, CSS3, Vanilla JS (ES6+), Fetch API | Zero build-tool complexity; loads fast; hosts free anywhere. |
| **Frontend Libraries** | CodeMirror 6, Chart.js, Marked.js, Highlight.js, Three.js / Canvas | All MIT/open-source; loaded via CDN or bundled locally. |
| **Backend** | Java 17, Spring Boot 3.3+, Spring Security (JWT), Spring Data JPA, Flyway | Industry-standard, modular, strongly typed; Flyway keeps MySQL schemas reproducible. |
| **Database** | MySQL 8.0 | Matches architecture requirement; widely supported on free cloud tiers. |
| **LLM / AI** | **Provider Router**: Google Gemini Free Tier + Groq Free Tier + **Ollama** (Llama/Qwen open-weights) | Zero mandatory cost. If one free API hits its daily rate limit, the router falls back to the next provider. |
| **Transcription & Media** | `yt-dlp`, `faster-whisper` (`tiny`/`base`), `Piper TTS` / `edge-tts`, `FFmpeg` | 100% free & open-source; runs on CPU without requiring paid GPU APIs. |
| **Code Sandbox** | **Piston** (open-source) or custom Docker + `ulimit`/non-root Python 3.11 & JDK 17 | Isolates untrusted student code with memory/CPU/time/network caps. |

---

## 9. Zero-Cost Cloud Deployment Strategy & Free-Tier Limits

> [!IMPORTANT]
> **Reality Check on Free Hosting:** Every zero-cost cloud service has strict limits (RAM, sleep timers, storage, or daily AI request caps). Below is how CodeQuest runs **24/7 independently of your laptop** while staying at **\$0/month** and preserving every feature.

### Recommended Zero-Cost Production Topology

1. **Frontend (`frontend/`):** **Cloudflare Pages** (or GitHub Pages)
   - *Free Limit:* Unlimited bandwidth, 500 builds/month, automatic HTTPS.
2. **Object Storage (Uploaded Videos & Generated Audio/MP4s):** **Cloudflare R2** or **Backblaze B2**
   - *Free Limit:* Cloudflare R2 gives **10 GB/month free** with zero egress fees (note: requires card verification on R2; **Backblaze B2** gives **10 GB free** without a card).
   - *Mitigation:* Auto-delete raw uploaded source videos 24 hours after transcription completes; keep only lightweight transcripts, compressed audio, and JSON timelines.
3. **Database (MySQL):** **Aiven for MySQL (Free Plan)** or **TiDB Cloud Serverless**
   - *Free Limit:* Aiven gives 1 GB storage / 1 GB RAM; TiDB Serverless gives **5 GB MySQL-compatible storage** with no credit card.
4. **Backend + AI Worker + Code Sandbox:**
   - **Option A — Single-VM Powerhouse (Best Performance, \$0/month): Oracle Cloud Infrastructure (OCI) Always Free**
     - *Specs:* Up to **4 ARM Ampere OCPUs, 24 GB RAM, 200 GB storage** permanently free.
     - *Why it wins:* Easily runs Spring Boot + MySQL + Python AI Worker (`faster-whisper` + `FFmpeg`) + Docker Code Sandbox side-by-side 24/7 with **no cold starts**. *(Note: OCI requires a credit/debit card for identity verification, though Always Free resources cost \$0).*
   - **Option B — Card-Free Distributed Free Tier (No Credit Card Required):**
     - **Backend (Spring Boot):** **Render** (Free Web Service: 512 MB RAM, sleeps after 15 min idle) or **Koyeb** (Free Nano instance). *Mitigation:* Use a lightweight JVM flag (`-Xmx350m`) and an external uptime ping (e.g., UptimeRobot free tier) if allowed, or accept a ~20s wake-up on first request.
     - **AI Media Worker:** **Hugging Face Spaces** (Free CPU Basic: **2 vCPU, 16 GB RAM**, sleeps after 48h inactivity) running the Python FastAPI/worker service! 16 GB RAM is plenty for `faster-whisper` + `FFmpeg` + `Piper TTS`.
     - **Code Sandbox:** Deploy **Piston** or the custom sandbox container on a separate **Render/Koyeb** free service or **Hugging Face Space** so it stays isolated from Spring Boot.

### Free-Tier AI Limit Mitigations (Keeping All Features Intact)
- **Rate Limits (RPM/RPD):** Queue AI Studio jobs in `ASYNC_JOBS` and process them sequentially with exponential backoff. Cache generated study notes/quizzes by content hash so identical pasted text or YouTube URLs never burn duplicate AI calls.
- **Upload Size Limits:** Cap user video uploads at **50 MB / 10 minutes** on the free tier (and compress audio to 16kHz mono before Whisper), preventing disk/RAM exhaustion.

---

## 10. Development Milestones & Testing Strategy

### Phased Milestones
1. **Milestone 1 — Foundation & Auth (Weeks 1–2):**
   - MySQL schema + Flyway migrations, Spring Boot project setup, JWT auth, User registration/login, basic frontend shell & routing.
2. **Milestone 2 — Guided Journey & Gamification (Weeks 3–4):**
   - Course/Level/Lesson CRUD, Student Progress tracking, XP/Level/Streak/Badge engine, Leaderboard API & UI, Student Dashboard.
3. **Milestone 3 — Isolated Coding Playground & Assessments (Weeks 5–6):**
   - Dockerized Python 3.11 & Java 17 sandbox service, Playground UI (CodeMirror), Quiz & Coding Challenge grading engine.
4. **Milestone 4 — AI Tutor & Adaptive Recommendations (Weeks 7–8):**
   - Multi-provider free LLM router (Gemini/Groq/Ollama), context-aware AI Tutor chat, rule+AI adaptive recommendation engine.
5. **Milestone 5 — AI Learning Studio & AI Instructor (Weeks 9–11):**
   - `ASYNC_JOBS` pipeline, Python worker (`yt-dlp`, `faster-whisper`, `Piper TTS`, `FFmpeg`), Source Reference citation mapper, Client-side lip-synced AI Instructor stage.
6. **Milestone 6 — Admin CMS, Hardening & Zero-Cost Cloud Deploy (Week 12):**
   - Admin dashboard, job retry/cleanup tools, security audit, and full cloud deployment (independent of laptop).

### Testing Strategy
- **Backend Unit & Integration Tests:** JUnit 5 + Mockito for XP/Adaptive logic; **Testcontainers (MySQL)** for JPA repository and Flyway migration verification.
- **Sandbox Security Tests:** Automated tests verifying infinite loops (`while True`), fork bombs, network calls (`curl`), and filesystem writes fail safely within timeout/memory caps.
- **AI & Worker Tests:** Mock LLM/Whisper responses in CI so tests run fast and free; verify Source Reference citation parsing.
- **End-to-End (E2E) Smoke Tests:** Playwright scripts testing Registration -> Lesson -> Playground Run -> Quiz Submit -> XP Update -> Studio Job Submission.

---

### Next Steps & Live Implementation Status

- [x] **Milestone 1 — Foundation & Auth:** Flyway V1–V5 migrations, Spring Security JWT auth, rate limiting, `AsyncJob` API, `OllamaAiProvider`.
- [x] **Milestone 2 — Guided Journey & Gamification:** Course/Level/Lesson/Assessment CMS, XP/Level/Streak/Badge engine, Leaderboard, Student Dashboard.
- [x] **Milestone 3 — Isolated Coding Playground:** Hardened Docker sandbox orchestrator (`server.py`, `codequest-runtime`), Resilience4j protection, `PlaygroundController`, vendored CodeMirror UI (`playground.html`). *(Live Docker security/benchmark checks await Docker Desktop installation on host.)*
- [x] **AI Tutor & Contextual Follow-Up Conversations:** `TutorConversation`/`TutorMessage` entities, `AiTutorService` (lesson + history + code + material context), Resilience4j, `TutorController`, and `tutor.html`.
- [x] **AI Learning Studio:** Text/Upload/URL source ingestion (with SSRF protection), async `AsyncJob` generation (`NOTES`, `VISUAL_DIAGRAM`, `QUIZ`, `FLASHCARDS`, `CHALLENGE`), `SourceReference` citations, grounded Tutor follow-up, and `studio.html`.
- [x] **AI Instructor & Synchronized Visual Teaching:** `InstructorService`/`InstructorController`, timeline synthesis + AI timeline generation, animated SVG avatar + synchronized visual canvas + `speechSynthesis` narration in `lesson.html`.
- [x] **Admin Dashboard Expansion:** Platform KPIs, user enable/disable & role controls, async job monitor & retry, sandbox/studio activity monitors, and Resilience4j circuit-breaker reset controls.
- [x] **Hardening, Accessibility, E2E & Deployment Prep:** Security headers (`X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`), disabled-user JWT revocation, hardened `application-prod.yml`, `:focus-visible` & `prefers-reduced-motion` accessibility styles, `EndToEndJourneyIntegrationTest`, updated CI, MySQL backup scripts (`scripts/backup-mysql.*`), and `docs/deployment.md`.
- [ ] **Final Cloud Deployment:** Provision ₹0 cloud hosts (Cloudflare Pages + OCI Always Free / Render + TiDB/Aiven MySQL) and run live Docker sandbox checks (`security_tests.py`, `benchmark.py`) on the Docker host.
