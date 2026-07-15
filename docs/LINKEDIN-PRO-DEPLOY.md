# Deploy commercial Copy to the public Vercel URL

This folder is **`AI-Mock-Interview-Platform - Copy`** (commercial product).

Public site: https://ai-mock-interview-platform-hazel.vercel.app

## Keep private

Never commit or put in frontend code:

- Owner email / WhatsApp / UPI ID
- API keys, JWT, DB passwords, Brevo / mail secrets

Set those **only** in Render (backend) env vars. See `deploy.env.example` (placeholders only).

Owner Pro access comes from `APP_OWNER_EMAIL` on the server and the `user.owner` flag — the frontend never hardcodes your email.

## Deploy

### Backend (Render)

1. Point the web service at this Copy codebase (same or separate GitHub repo).
2. Set env vars from `deploy.env.example` (real values only in the dashboard).
3. Set `CORS_ALLOWED_ORIGINS=https://ai-mock-interview-platform-hazel.vercel.app`
4. Set `APP_FRONTEND_BASE_URL=https://ai-mock-interview-platform-hazel.vercel.app`

### Frontend (Vercel)

1. Root directory: `frontend`
2. `VITE_API_BASE_URL` = your Render backend URL
3. Redeploy so the hazel.vercel.app domain serves this Copy build

### Local

```powershell
cd "E:\AI-Mock-Interview-Platform - Copy\backend"
# Put personal values in gitignored application-local.properties
mvn spring-boot:run

cd "E:\AI-Mock-Interview-Platform - Copy\frontend"
npm run dev
```
