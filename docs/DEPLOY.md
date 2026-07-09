# InterviewAI — Deploy Online (Free)

This guide deploys your app using **100% free tiers**:

| Part | Service | Free tier notes |
|------|---------|-----------------|
| Frontend | [Vercel](https://vercel.com) | Unlimited hobby projects |
| Backend | [Render](https://render.com) | Free web service (sleeps after 15 min idle, ~30s wake) |
| Database | [Neon](https://neon.tech) | Free PostgreSQL (512 MB, always-on) |

**Total cost: $0/month** for portfolio / light use.

---

## Step 1 — Push code to GitHub

```bash
git init
git add .
git commit -m "Prepare for deployment"
git branch -M main
git remote add origin https://github.com/YOUR_USERNAME/AI-Mock-Interview-Platform.git
git push -u origin main
```

> Do **not** commit `application-local.properties` or real API keys. They are already in `.gitignore`.

---

## Step 2 — Free PostgreSQL on Neon

1. Go to [neon.tech](https://neon.tech) → Sign up (free).
2. Create a project → name it `interview-platform`.
3. Open **Dashboard → Connection details**.
4. Copy these values (you will need them for Render):

| Neon field | Render env var |
|------------|----------------|
| Host + database | Build JDBC URL (see below) |
| User | `SPRING_DATASOURCE_USERNAME` |
| Password | `SPRING_DATASOURCE_PASSWORD` |

**JDBC URL format** (replace values from Neon):

```
jdbc:postgresql://ep-xxxx.us-east-1.aws.neon.tech/neondb?sslmode=require
```

Set on Render as `SPRING_DATASOURCE_URL`.

---

## Step 3 — Deploy backend on Render

1. Go to [dashboard.render.com](https://dashboard.render.com) → **New +** → **Web Service**.
2. Connect your GitHub repo.
3. Settings:

| Setting | Value |
|---------|--------|
| Name | `ai-interview-api` |
| Region | Closest to you |
| Branch | `main` |
| Root Directory | `backend` |
| Runtime | **Docker** |
| Plan | **Free** |

4. **Environment variables** (Environment tab):

| Key | Value |
|-----|--------|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `GEMINI_API_KEY` | Your Gemini API key |
| `JWT_SECRET` | Long random string (32+ chars) |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://...` from Neon |
| `SPRING_DATASOURCE_USERNAME` | Neon username |
| `SPRING_DATASOURCE_PASSWORD` | Neon password |
| `CORS_ALLOWED_ORIGINS` | `https://YOUR-APP.vercel.app,https://*.vercel.app` |

5. Click **Create Web Service**. Wait ~5–10 min for first build.
6. Copy your backend URL, e.g. `https://ai-interview-api.onrender.com`.
7. Test: open `https://ai-interview-api.onrender.com/hello` — should return a response.

> **Cold starts:** Free Render sleeps when idle. First request after ~15 min may take 30–60 seconds.

---

## Step 4 — Deploy frontend on Vercel

1. Go to [vercel.com](https://vercel.com) → **Add New → Project**.
2. Import your GitHub repo.
3. Settings:

| Setting | Value |
|---------|--------|
| Framework Preset | Vite |
| Root Directory | `frontend` |
| Build Command | `npm run build` |
| Output Directory | `dist` |

4. **Environment variable:**

| Key | Value |
|-----|--------|
| `VITE_API_BASE_URL` | `https://ai-interview-api.onrender.com` (your Render URL, no trailing slash) |

5. Click **Deploy**.
6. Copy your Vercel URL, e.g. `https://ai-mock-interview.vercel.app`.

---

## Step 5 — Update CORS on Render

Go back to Render → your backend → **Environment**:

Update `CORS_ALLOWED_ORIGINS` to your exact Vercel URL:

```
https://ai-mock-interview.vercel.app,https://*.vercel.app
```

Save → Render will redeploy automatically.

---

## Step 6 — Test live app

1. Open your Vercel URL.
2. Register a new account.
3. Try a text interview or video interview.

---

## Optional — Email OTP in production

OTP email uses Gmail SMTP in `application-local.properties`. For production:

1. Add the same mail settings as Render env vars, **or**
2. Use register/login without OTP if email is not configured (check your auth flow).

Add to Render if you want mail:

```
SPRING_MAIL_USERNAME=your@gmail.com
SPRING_MAIL_PASSWORD=your-app-password
```

And extend `application-prod.properties` with mail settings if needed.

---

## Optional — Google Sign-In on live site

1. [Google Cloud Console](https://console.cloud.google.com) → OAuth client.
2. Add authorized JavaScript origin: `https://YOUR-APP.vercel.app`
3. Set `VITE_GOOGLE_CLIENT_ID` in Vercel if your app uses it.

---

## Troubleshooting

| Problem | Fix |
|---------|-----|
| Frontend can't reach API | Check `VITE_API_BASE_URL` in Vercel, redeploy frontend |
| CORS error in browser | Add exact Vercel URL to `CORS_ALLOWED_ORIGINS` on Render |
| 401 on all API calls | Log in again after deploy (new JWT secret) |
| Backend very slow first load | Normal on Render free tier — wait for wake-up |
| DB connection failed | Verify Neon JDBC URL and `sslmode=require` |
| Profile photos disappear | Render free disk is ephemeral — expected for free tier |

---

## Architecture

```
User → Vercel (React) → Render (Spring Boot) → Neon (PostgreSQL)
                              ↓
                         Gemini API
```

---

## Keep local dev working

Local development still uses **MySQL** on localhost. Production uses **PostgreSQL** on Neon. No code changes needed — only different env vars per environment.
