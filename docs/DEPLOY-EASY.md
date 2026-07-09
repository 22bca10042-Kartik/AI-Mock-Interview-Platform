# InterviewAI — Easy Deploy Guide (Free)

This guide assumes **no deployment experience**. Follow each step in order.

---

## What you are building online

Your app has 3 parts that must live on the internet:

```
[ Users browser ]
       |
       v
  VERCEL ............... your website (React UI)
       |
       v
  RENDER ............... your API (Spring Boot backend)
       |
       +---> NEON ........ database (PostgreSQL)
       +---> GEMINI ...... AI (Google API key you already use)
```

**All three services below have free plans.**

| Service | What it hosts | Sign up |
|---------|---------------|---------|
| GitHub | Your code | github.com |
| Neon | Database | neon.tech |
| Render | Backend API | render.com |
| Vercel | Website | vercel.com |

---

## BEFORE YOU START — checklist

- [ ] Project works on your PC (backend on port 8080, frontend on 5173)
- [ ] You have a **Gemini API key** (same one in `application.properties`)
- [ ] A **GitHub account**
- [ ] Gmail app password (for OTP registration emails) — optional but recommended

---

## STEP 1 — Put your code on GitHub

GitHub stores your code so Vercel and Render can download it.

### 1.1 Create empty repo on GitHub

1. Open https://github.com/new
2. Repository name: `InterviewAI` (or `interview-ai`)
3. Keep it **Public** or **Private** (both work)
4. Do **NOT** check "Add README"
5. Click **Create repository**

### 1.2 Push your project from your PC

Open PowerShell in your project folder:

```powershell
cd E:\AI-Mock-Interview-Platform

git init
git add .
git commit -m "Initial commit for deployment"
git branch -M main
git remote add origin https://github.com/YOUR_GITHUB_USERNAME/InterviewAI.git
git push -u origin main
```

Replace `YOUR_GITHUB_USERNAME` with your real username.

> **Important:** `application-local.properties` is ignored by git (secrets stay local). Good.

---

## STEP 2 — Create free database (Neon)

Your live app cannot use MySQL on your laptop. We use **Neon** (free PostgreSQL in the cloud).

### 2.1 Sign up

1. Go to https://neon.tech
2. Sign up with GitHub (easiest)

### 2.2 Create project

1. Click **New Project**
2. Name: `interview-platform`
3. Region: pick closest to you (e.g. AWS Mumbai / US East)
4. Click **Create**

### 2.3 Copy connection info

On the project dashboard, open **Connection details** (or Dashboard → Connect).

Write down on Notepad:

| What Neon shows | You need it for |
|-----------------|-----------------|
| **Host** (e.g. `ep-cool-name-123456.us-east-1.aws.neon.tech`) | JDBC URL |
| **Database name** (often `neondb`) | JDBC URL |
| **User** | `SPRING_DATASOURCE_USERNAME` |
| **Password** | `SPRING_DATASOURCE_PASSWORD` |

### 2.4 Build your JDBC URL

Format:

```
jdbc:postgresql://HOST/DATABASE?sslmode=require
```

**Example** (yours will differ):

```
jdbc:postgresql://ep-cool-name-123456.us-east-1.aws.neon.tech/neondb?sslmode=require
```

Save this — you paste it into Render in Step 3.

---

## STEP 3 — Deploy backend on Render

Render runs your Spring Boot API 24/7 (free tier sleeps when unused).

### 3.1 Sign up

1. Go to https://render.com
2. Sign up with **GitHub**

### 3.2 Create web service

1. Click **New +** → **Web Service**
2. Connect your GitHub account if asked
3. Find repo `AI-Mock-Interview-Platform` → **Connect**

### 3.3 Configure service

Fill in exactly:

| Field | Value |
|-------|--------|
| **Name** | `ai-interview-api` (or any name) |
| **Region** | Same region as Neon if possible |
| **Branch** | `main` |
| **Root Directory** | `backend` |
| **Runtime** | **Docker** |
| **Instance Type** | **Free** |

Leave Build Command empty (Dockerfile handles it).

### 3.4 Add environment variables

Scroll to **Environment Variables** → Add each one:

| Key | Value |
|-----|--------|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `GEMINI_API_KEY` | paste your Gemini API key |
| `JWT_SECRET` | invent a long random string, e.g. `MySuperSecretJwtKey2026ForInterviewPlatform!!` |
| `SPRING_DATASOURCE_URL` | your JDBC URL from Step 2.4 |
| `SPRING_DATASOURCE_USERNAME` | Neon username |
| `SPRING_DATASOURCE_PASSWORD` | Neon password |
| `CORS_ALLOWED_ORIGINS` | `https://*.vercel.app` (we fix exact URL in Step 5) |

Optional — for **registration OTP emails**:

| Key | Value |
|-----|--------|
| `SPRING_MAIL_USERNAME` | your Gmail address |
| `SPRING_MAIL_PASSWORD` | Gmail app password (not normal password) |

### 3.5 Deploy

1. Click **Create Web Service**
2. Wait **5–15 minutes** (first Docker build is slow)
3. Status should become **Live** (green)

### 3.6 Test backend

Copy your Render URL from the top, e.g.:

```
https://ai-interview-api.onrender.com
```

Open in browser:

```
https://ai-interview-api.onrender.com/hello
```

You should see: `Welcome to InterviewAI`

If you see that — backend works.

---

## STEP 4 — Deploy frontend on Vercel

Vercel hosts your React website on a public URL.

### 4.1 Sign up

1. Go to https://vercel.com
2. Sign up with **GitHub**

### 4.2 Import project

1. Click **Add New…** → **Project**
2. Find `AI-Mock-Interview-Platform` → **Import**

### 4.3 Configure build

| Field | Value |
|-------|--------|
| **Framework Preset** | Vite (auto-detected) |
| **Root Directory** | Click Edit → type `frontend` |
| **Build Command** | `npm run build` |
| **Output Directory** | `dist` |

### 4.4 Environment variable (CRITICAL)

Expand **Environment Variables**:

| Name | Value |
|------|--------|
| `VITE_API_BASE_URL` | `https://ai-interview-api.onrender.com` |

Use **your real Render URL** from Step 3.6.  
**No slash** at the end.

### 4.5 Deploy

1. Click **Deploy**
2. Wait 1–3 minutes
3. Vercel shows: **Congratulations!** with a URL like:

```
https://ai-mock-interview-platform.vercel.app
```

That is your **public website**.

---

## STEP 5 — Connect frontend and backend (CORS)

The browser blocks requests unless the backend allows your Vercel URL.

1. Go back to **Render** → your `ai-interview-api` service
2. Click **Environment** (left menu)
3. Edit `CORS_ALLOWED_ORIGINS` to:

```
https://YOUR-EXACT-VERCEL-URL.vercel.app,https://*.vercel.app
```

Example:

```
https://ai-mock-interview-platform.vercel.app,https://*.vercel.app
```

4. Click **Save Changes** — Render redeploys (2–5 min)

5. On **Vercel**, if you changed anything, click **Redeploy** (optional)

---

## STEP 6 — Test your live app

1. Open your **Vercel URL** in Chrome/Edge
2. Click **Register**
3. Enter email → receive OTP (needs mail env vars on Render)
4. Complete registration → **Login**
5. Try **Text Practice** or **Pro Video Interview**

Share your Vercel link — anyone in the world can use it.

---

## Common problems

### "Site loads but login/API fails"

- Check `VITE_API_BASE_URL` on Vercel matches Render URL exactly
- Redeploy Vercel after changing env vars

### Red CORS error in browser console (F12)

- Fix `CORS_ALLOWED_ORIGINS` on Render with your exact Vercel URL

### Backend takes 30–60 seconds first time

- **Normal** on Render free plan (was sleeping). Wait and refresh.

### Render build failed

- Open **Logs** tab on Render
- Usually wrong database URL or missing `GEMINI_API_KEY`

### OTP email not sent on register

- Add `SPRING_MAIL_USERNAME` and `SPRING_MAIL_PASSWORD` on Render
- Use Gmail **App Password**: https://myaccount.google.com/apppasswords

### Database connection error

- JDBC URL must include `?sslmode=require`
- Username/password must match Neon exactly

---

## Your final URLs (save these)

| What | URL |
|------|-----|
| **Public app (share this)** | `https://________.vercel.app` |
| Backend API | `https://________.onrender.com` |
| Database | Neon dashboard (not public) |

---

## Updating after you change code

```powershell
git add .
git commit -m "My update"
git push
```

- **Vercel** redeploys frontend automatically
- **Render** redeploys backend automatically

Wait a few minutes, then refresh your live site.

---

## Cost reminder

| Service | Cost |
|---------|------|
| GitHub | Free |
| Neon | Free tier |
| Render | Free (sleeps when idle) |
| Vercel | Free |
| Gemini API | Free tier with limits |

**Total: $0/month** for light use.

---

Need the shorter technical version? See [DEPLOY.md](./DEPLOY.md).
