# InterviewAI

A mock interview platform I built to practise for placements. You pick a role or a company, and it interviews you: by text, or by voice with your camera on. Then it scores your answers and tells you where you went wrong. It also has a coding round where your code is actually compiled and run against test cases, not just read by an AI.

**Live:** https://ai-mock-interview-platform-hazel.vercel.app
(The backend is on Render's free plan, so the first request after it has been idle can take up to a minute.)

## What it does

- **Text practice.** Enter a role (say, "Java backend developer"). Gemini writes the questions, you type answers, and you get a score and feedback for each answer.
- **Video interview.** The interviewer asks its questions out loud (Gemini TTS). You answer by speaking, and your answer is transcribed. The camera stays on, and there's basic proctoring: switching tabs, leaving the window or exiting fullscreen counts as a warning, and the second warning ends the interview.
- **Coding round.** You get a problem with a Monaco editor and can write in Python, Java, C++, C or JavaScript. Your code runs on Judge0 against the visible examples and against hidden test cases. Hidden inputs never reach the browser, so a solution that hardcodes the sample output fails.
- **Resume analysis.** Upload a PDF, and it reads the text (PDFBox), points out weak spots and can run an interview based on what's in your resume.
- **Company packs.** Interviews tuned to a specific company (TCS, Infosys, Amazon, Google and others).
- **History.** Every interview is saved with its report, so you can see whether you're improving.

There's also sign-up with email OTP or Google, JWT auth, free and Pro plans with usage limits, and a UPI payment flow where I approve payments manually. I didn't want to sign up for a payment gateway for a side project.

## Stack

| Part | Tech |
|---|---|
| Frontend | React 19, Vite, React Router, Monaco editor |
| Backend | Java 21, Spring Boot 3.5, Spring Security + JWT, Spring Data JPA |
| Database | MySQL (in production: TiDB Cloud, which speaks MySQL) |
| AI | Google Gemini 2.5 Flash for questions and evaluation, Gemini TTS for the voice |
| Code execution | Judge0 |
| Email | Brevo (OTP mails) |
| Hosting | Vercel (frontend), Render (backend, Docker) |

Everything runs on free tiers. That caused one real outage: the first database host (Aiven) powered off free databases that saw no traffic, so logins started failing with 500 errors while pages that didn't need the database still loaded. A keep-alive query fixed it for a while, until Aiven dropped free MySQL altogether, and I moved to TiDB. The backend didn't need any code changes for the move, only a new connection URL.

## Project layout

```
backend/    Spring Boot API
  controller/   REST endpoints (auth, ai, coding, resume, billing, profile...)
  service/      the actual logic: Gemini calls, judging, plans, OTP, email
  coding/       one adapter per language that wraps the user's function in a runnable program for Judge0
  security/     JWT filter, device binding
frontend/   React app (pages/, components/, hooks/ for camera, voice and proctoring)
docs/       deployment notes
```

## Running it locally

You need Java 21, Maven, Node 20+, a MySQL database and a Gemini API key (free from https://aistudio.google.com/apikey).

1. Create the database:
   ```sql
   CREATE DATABASE interview_platform;
   ```
2. Copy `backend/src/main/resources/application-local.properties.example` to `application-local.properties` in the same folder, then fill in your Gemini key, your DB password, a JWT secret and your mail credentials. Git ignores this file.
3. Start the backend. Hibernate creates the tables on first run.
   ```bash
   cd backend
   mvn spring-boot:run
   ```
4. Start the frontend:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
5. Open http://localhost:5173 and register.

Or run everything with Docker: `GEMINI_API_KEY=your_key docker compose up --build`. The frontend is then at `localhost:3000` and the backend at `localhost:8080`.

Deployment steps are in [docs/DEPLOY.md](docs/DEPLOY.md).

## Things I'd still like to fix

- The proctoring runs in the browser, so someone determined could get around it. It's there to keep honest people honest, not to be a real exam lock.
- The voice interview depends on Gemini's free quota. On a busy day you can hit the limit and have to wait.
- The public Judge0 instance is rate-limited, so heavy use of the coding round would need my own Judge0 server.

---

Built by Kartik Kumar.
