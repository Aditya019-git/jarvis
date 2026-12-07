# Deploying Jarvis (Multi-User Cloud Web App)

Jarvis is built as a multi-user platform with strict per-user data isolation (`JWT` + `AES-256-GCM` credential encryption). Once deployed, you and your friends can register separate accounts, upload separate resumes/certificates, and connect your own Gmail App Passwords.

---

## Option A (Recommended & Easiest): Vercel (Frontend) + Render (Backend, Worker & PostgreSQL)

### Step 1: Push Your Code to GitHub
1. Run `.\make-git-commits.ps1` inside `D:\projects\Jarvis` (creates 18 clean modular commits locally without pushing).
2. Review commits: `git log --oneline` and verify `git status` shows no `.env`, `data/`, or `storage/` files.
3. Push once to your GitHub repo:
   ```powershell
   git remote add origin https://github.com/<your-username>/<your-repo>.git
   git branch -M main
   git push -u origin main
   ```

### Step 2: Deploy PostgreSQL + Backend + Playwright Worker on Render
You can deploy automatically with `render.yaml` (**New -> Blueprint** on [render.com](https://render.com) and select your GitHub repo), OR create services manually:

1. **PostgreSQL Database** (Render Postgres or [Neon.tech](https://neon.tech) free tier):
   - Copy the JDBC connection details (`POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, or full `DATABASE_URL=jdbc:postgresql://...`).
2. **Playwright Worker (`jarvis-worker`)** *(optional for basic Email/WhatsApp, required for Career Form Filler & Chromium Resume PDF rendering — PDFBox fallback still works if omitted)*:
   - Root Directory: `jarvis-worker` | Runtime: `Docker`
   - Env var: `JARVIS_WORKER_SECRET=<random-secret-string>`
3. **Spring Boot Backend (`jarvis-backend`)**:
   - Root Directory: `jarvis-backend` | Runtime: `Docker`
   - Health Check Path: `/actuator/health`
   - Required Environment Variables:
     | Variable | Example Value |
     |---|---|
     | `SPRING_PROFILES_ACTIVE` | `prod` |
     | `DATABASE_URL` | `jdbc:postgresql://<host>:5432/<db>?sslmode=require` *(or `POSTGRES_HOST`/`POSTGRES_PORT`/`POSTGRES_DB`)* |
     | `POSTGRES_USER` | `<db-user>` |
     | `POSTGRES_PASSWORD` | `<db-password>` |
     | `JARVIS_JWT_SECRET` | `<64+ char random secret>` |
     | `JARVIS_ENCRYPTION_KEY` | `<32+ char random secret>` |
     | `JARVIS_OWNER_EMAIL` | `adityapande019@gmail.com` |
     | `JARVIS_FRONTEND_URL` | `https://<your-vercel-app>.vercel.app` *(comma-separated if multiple)* |
     | `GEMINI_API_KEY` | `<your Gemini API key>` |
     | `GEMINI_DEFAULT_MODEL` | `gemini-3.5-flash-lite` |
     | `JARVIS_WORKER_URL` | `https://<your-worker>.onrender.com` *(include `https://`)* |
     | `JARVIS_WORKER_SECRET` | `<same secret as jarvis-worker>` |
   - **Important for Persistent File Storage**: Attach a Persistent Disk mounted at `/app/storage` on Render (so uploaded resumes & certificates survive redeploys).

### Step 3: Deploy Frontend on Vercel (Free)
1. Go to [vercel.com](https://vercel.com) -> **Add New Project** -> Import your GitHub repository.
2. Set **Root Directory** to `jarvis-frontend` (Framework preset: `Vite`).
3. Add Environment Variable:
   - `VITE_API_BASE_URL` = `https://<your-jarvis-backend>.onrender.com` *(no trailing slash!)*
4. Click **Deploy**. (`jarvis-frontend/vercel.json` handles SPA routing automatically.)
5. Copy your live Vercel URL (`https://<your-app>.vercel.app`) back into Render's `JARVIS_FRONTEND_URL` env var on `jarvis-backend` and redeploy so CORS allows your live domain.

---

## Option B: Single VPS / Oracle Cloud / DigitalOcean (Docker Compose)

```bash
git clone https://github.com/<your-username>/<your-repo>.git
cd <your-repo>
cp .env.example .env
# Edit .env with strong JARVIS_JWT_SECRET, JARVIS_ENCRYPTION_KEY, POSTGRES_PASSWORD, GEMINI_API_KEY, JARVIS_FRONTEND_URL
docker compose up -d --build
```

---

## Onboarding Friends Safely
- Every friend registers their own email & password on the live web app (automatically assigned `MEMBER` role; only `JARVIS_OWNER_EMAIL` gets `OWNER` governance).
- Under **Apply Studio -> Connect SMTP Account**, each friend connects their **own** Gmail + 16-char Google App Password (encrypted per-user with AES-256-GCM).
- Under **Owner Governance**, you can manage per-member daily AI request caps, monthly token budgets, and Owner-reserved AI budget %.
