# Jarvis — AI Job Apply Agent

**Jarvis** is a multi-user, human-in-the-loop AI job application preparation, submission assistance, inbox intelligence, and application tracking platform built on Spring Boot 3.4, React 19, PostgreSQL/Flyway, Google Gemini, and Playwright.

## Architecture

| Component | Stack | Default Port | Role |
|---|---|---|---|
| `jarvis-frontend` | React 19, TypeScript, Vite, Tailwind CSS v4 | `5173` | Responsive multi-user UI (Bright/Dark mode), Document Vault, Job Intake, Custom JD Resume Builder, Apply Studio, Tracker, Inbox Alerts & Owner Governance |
| `jarvis-backend` | Java 21, Spring Boot 3.4.3, Spring Security JWT, JPA, Flyway (`V1–V6`), PDFBox, Thumbnailator, Jakarta Mail | `8080` | Multi-user isolation, role-specific profiles, immutable document vault, Gemini (`gemini-3.5-flash-lite`) + Owner-priority AI scheduler, async non-blocking SMTP/Gmail dispatch, IMAPS reply watcher & external company mail alerts, tracking & governance |
| `jarvis-worker` | Node.js, TypeScript, Express, Playwright (Chromium) | `8090` | Career-site & Google Forms inspection, CAPTCHA/OTP/login blocker pause, safe fill + file copy upload, preview screenshot, approval-gated submit, and headless Chromium A4 PDF rendering for custom resumes |
| Database | PostgreSQL 16 (`prod`) / H2 PostgreSQL-mode (`dev`) | `5432` | Relational schema versioned via Flyway (`V1` through `V6`) |

## Key Capabilities
- **Strict Multi-User Isolation (RBAC)**: Every private record (profile, resume, certificate, email credential, application, reply) is strictly `userId`-scoped; `OWNER` governance sees only aggregate AI quota and account status.
- **Role-Specific Professional Profiles & Immutable Document Vault**: Maintain Fresher & Experienced variants with separate skills, projects, experience, and sender accounts; original uploads stay immutable with SHA-256 checksums and separate compressed/renamed `DocumentVariant` copies.
- **Multimodal Custom JD-Tailored Resume Builder**: Captures a visual snapshot of your original resume layout (`PDFRenderer`) + extracted text, uses Gemini to tailor keywords/bullets to the target JD while preserving your format, and renders a clean A4 PDF via Playwright Chromium (with PDFBox fallback).
- **Instant Non-Blocking Email Send + Multi-Attachment Support**: Validates upfront, marks `APPLIED` immediately so you can move to the next job without waiting on SMTP uploads, transitions to `SUBMITTED` on provider confirmation, or truthfully marks `FAILED` and alerts you with one-click retry if delivery fails.
- **IMAPS Employer Reply Watcher & External Primary Inbox Alerts**: Monitors connected Gmail inboxes (read-only IMAPS) to auto-detect replies to tracked applications (auto-updating `INTERVIEW` / `REJECTED` statuses + AI reply drafting) and alerts you to external company/recruiter emails while filtering out newsletters, OTPs, and promotions.
- **Human-in-the-Loop WhatsApp & Playwright Form Assist**: Prefilled WhatsApp Web/Desktop handoff (`target="jarvis_whatsapp_web"`) and Playwright career-form inspection that pauses immediately on CAPTCHA, OTP, or login walls.

## Quick Start (Local Development)

1. Copy `.env.example` to `.env` and fill in `GEMINI_API_KEY` and optional `JARVIS_OWNER_EMAIL`.
   - Without `GEMINI_API_KEY`, Jarvis transparently falls back to Local Heuristic mode.
2. Start all three services:
   ```powershell
   .\start-dev.ps1
   ```
3. Open **http://localhost:5173** and register your account.
4. Swagger / OpenAPI docs: **http://localhost:8080/swagger-ui.html**

## Cloud & Docker Deployment

See [DEPLOYMENT.md](./DEPLOYMENT.md) for step-by-step **Vercel + Render** and **Docker Compose** deployment instructions.
