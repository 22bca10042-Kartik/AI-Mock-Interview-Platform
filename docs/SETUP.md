# InterviewAI

**Ace Your Next Interview** — AI-powered mock interviews, live video practice, coding rounds, and resume analysis.

## Quick Start

1. Create MySQL database: `interview_platform`
2. Configure `backend/src/main/resources/application.properties` (DB + Gemini key)
3. `cd backend && mvn spring-boot:run`
4. `cd frontend && npm install && npm run dev`
5. Open http://localhost:5173 and register

## Docker

```bash
export GEMINI_API_KEY=your_key
docker compose up --build
```

Frontend: http://localhost:3000 | Backend: http://localhost:8080

## Features

- Pro Video Interview (voice, camera, proctoring, coding)
- Text Practice interviews
- Coding round with test cases
- Resume analyzer
- Interview history with AI reports and scores
- JWT-secured APIs

## Stack

React 19 + Vite | Spring Boot 3.5 | MySQL | Gemini API

## Deploy live (free)

See **[docs/DEPLOY.md](./DEPLOY.md)** — Vercel (frontend) + Render (backend) + Neon (database), $0/month.
