# Zero-Cost Deployment — No Card Required

Keeps **https://ai-mock-interview-platform-hazel.vercel.app** running for ₹0/month
with no payment method on file anywhere. The public URL never changes.

---

## Why the site went down

Railway's free credit expired and took the **MySQL database** with it. Hibernate
runs `ddl-auto=update` at startup, which needs a live database *before* the web
server opens its port — so with no database the backend never finishes booting.
That is why `/hello` hangs instead of answering.

Vercel was never the problem. It is free forever and still serves the site.

---

## The stack

| Layer | Host | Cost | Card | Idle behaviour |
|-------|------|------|------|----------------|
| Frontend | **Vercel** | Free | No | Never sleeps |
| Backend | **Render** free web service | Free | No | Spins down after 15 min idle — see below |
| Database | **Aiven for MySQL**, free plan | Free | No | Never sleeps |

### Hosts checked and rejected (August 2026)

- **Hugging Face Spaces** — Docker Spaces now require a PRO subscription
  ($9/mo). Only *static* Spaces are free. Creating one returns HTTP 402.
- **Koyeb** — the free compute tier is gone; plans start at $29/mo.
- **Oracle Cloud / Google Cloud always-free** — genuinely always-on and never
  billed, but both require a card for identity verification. Ruled out by choice.
- **Railway** — expiring credit, which is what broke the site originally.

Nothing free is *both* card-free and free of an idle timer. Render plus a keep-alive
ping is the closest thing, and behaves identically from a visitor's point of view.

### About the 15-minute timer

Render gives **750 free instance hours per month** and a month is about **730
hours**, so one service can run continuously all month within the free
allowance. A ping every 10 minutes means the 15-minute idle timer never fires and
nobody ever hits a cold start.

The catch: this only works for **one** free service per account. A second free
service and both run out of hours partway through the month.

---

## 1. The database (Aiven)

1. https://aiven.io/free-mysql-database → sign up with Google or GitHub. No card.
2. Create service → **MySQL** → plan **Free** → wait for **Running**.
3. From *Connection information* copy the host, port (usually **not** 3306),
   user (`avnadmin`) and password.

The JDBC URL:

```text
jdbc:mysql://HOST:PORT/defaultdb?sslMode=REQUIRED&allowPublicKeyRetrieval=true&serverTimezone=UTC
```

Tables are created automatically on first boot. **Old users are not recoverable**
unless a `railway-backup.sql` survives on your PC — the Railway database was
deleted with the account. If you have one:

```powershell
mysql -h HOST -P PORT -u avnadmin -p defaultdb --ssl-mode=REQUIRED < railway-backup.sql
```

---

## 2. The backend (Render)

Render builds from GitHub, so the code must be pushed before deploying.

If the service already exists, open it and go to **Environment**. If not, create a
new **Web Service** from this repository — `render.yaml` already describes it
(Docker runtime, `./backend/Dockerfile`, health check `/hello`, free plan).

Set these, copying the values from `deploy/render-secrets.env`:

| Key | Value |
|-----|-------|
| `SPRING_DATASOURCE_URL` | the JDBC URL from §1 |
| `SPRING_DATASOURCE_USERNAME` | `avnadmin` |
| `SPRING_DATASOURCE_PASSWORD` | Aiven password |
| `GEMINI_API_KEY` | Google AI Studio key |
| `JWT_SECRET` | 64 random chars |
| `PAYMENT_APPROVE_SECRET` | 64 random chars — **never** leave as a placeholder |
| `BREVO_API_KEY` | Brevo key — required on Render, see below |
| `BREVO_SENDER_EMAIL` | your verified Brevo sender |
| `CORS_ALLOWED_ORIGINS` | `https://ai-mock-interview-platform-hazel.vercel.app` |
| `APP_FRONTEND_BASE_URL` | same as above |
| `APP_PUBLIC_BASE_URL` | your `https://….onrender.com` address |
| `APP_OWNER_EMAIL` / `APP_OWNER_NOTIFY_EMAIL` | your owner and alert emails |
| `APP_UPI_ID` | your UPI id |

`SPRING_PROFILES_ACTIVE` must be `prod`.

> **Email on Render:** outbound SMTP on port 587 is blocked on the free tier, so
> Gmail credentials alone will not deliver OTP codes. `BREVO_API_KEY` sends them
> over HTTPS instead. Brevo's free tier needs no card.

Save, let it redeploy, then check:

```bash
curl https://YOUR-SERVICE.onrender.com/hello
```

should return `Welcome to InterviewAI`.

---

## 3. The frontend (Vercel)

Settings → Environment Variables:

| Key | Value |
|-----|-------|
| `VITE_API_BASE_URL` | `https://YOUR-SERVICE.onrender.com` |

No trailing slash. Then **Deployments → Redeploy**. Vite bakes this in at build
time, so saving alone changes nothing.

---

## 4. Keep it warm

1. https://cron-job.org — free, no card.
2. New cronjob → `https://YOUR-SERVICE.onrender.com/hello`
3. Interval: **every 10 minutes**. Save and enable.

`/hello` touches no database, so the ping is nearly free.

> Do not use GitHub Actions for this. A 10-minute schedule is ~4,300 runs a
> month, and Actions bills private repositories by the minute against a 2,000
> minute allowance — it would run out. cron-job.org has no such limit.

---

## 5. Backups — free tiers have none

Once a month, from your PC:

```powershell
mysqldump -h HOST -P PORT -u avnadmin -p defaultdb --ssl-mode=REQUIRED --single-transaction --routines --triggers > E:\backups\interviewai-2026-08.sql
```

Keep it **outside** the repo. A dump holds every user's email and password hash —
treat it as a credential.

---

## 6. Keeping credentials from leaking

### Verified clean

A scan of the full git history across all branches found **no secret has ever been
committed** — only placeholders. Every value in `application.properties` and
`application-prod.properties` is a `${ENV_VAR}` reference,
`application-local.properties` appears in no commit, and `database/users.sql` is
schema with no rows.

### The rule

Real values live in exactly three dashboards — **Aiven**, **Render**, **Vercel** —
plus `deploy/render-secrets.env` on your own machine, which is gitignored. Never
in a commit, a screenshot, or a chat message.

`VITE_*` is the trap: anything with that prefix is compiled into the public
JavaScript bundle. `VITE_API_BASE_URL` is a URL, so it is fine. An API key there
would be readable by every visitor.

### The guard rail

`.githooks/pre-commit` refuses any commit carrying a Google/Brevo/Razorpay/Stripe
key, a private key block, a MySQL URL with an inline password, a hardcoded
`password=`/`secret=` in config, or an `application-local.properties` / `.env` /
`*-backup.sql` file. Active in this clone; on another machine run
`git config core.hooksPath .githooks`.

### Rotate anything that has been exposed

All free to regenerate:

| Secret | Where |
|--------|-------|
| `GEMINI_API_KEY` | Google AI Studio → delete, create new |
| `BREVO_API_KEY` | Brevo → SMTP & API → regenerate |
| `SPRING_MAIL_PASSWORD` | Google Account → App passwords → revoke |
| `JWT_SECRET` | new random string *(logs everyone out — expected)* |
| `PAYMENT_APPROVE_SECRET` | new random string |
| `RAZORPAY_KEY_SECRET` | Razorpay dashboard → regenerate |

Generate a new random secret:

```powershell
-join ((48..57)+(65..90)+(97..122) | Get-Random -Count 64 | ForEach-Object {[char]$_})
```

---

## 7. Code changes made for free hosting

- **Avatars moved into the database.** Free hosts wipe the container filesystem on
  every restart, so file-backed profile photos vanished and left broken images.
  They are now rows in `profile_photos`, served from
  `GET /api/profile/photo/{userId}`, downscaled to 512 px JPEG on upload — which
  keeps the free database small and strips EXIF GPS data from phone photos.
- **Database reconnect settings** in `application-prod.properties`, so a
  maintenance restart costs a few failed requests instead of a dead service.
- **`PAYMENT_APPROVE_SECRET` hardened** — the approve endpoint previously fell back
  to a placeholder committed in the repo, which would have let anyone mark payments
  as received. Blank and placeholder values are now rejected outright, and the
  comparison is constant-time.

---

## 8. If something breaks

| Symptom | Cause | Fix |
|---------|-------|-----|
| `/hello` hangs forever | cannot reach the database at boot | check the three `SPRING_DATASOURCE_*` values |
| First visit takes ~1 min | the service had gone to sleep | confirm the cron-job.org ping is enabled |
| Service suspended mid-month | free instance hours exhausted | delete any other free Render service |
| CORS error in console | origin mismatch | `CORS_ALLOWED_ORIGINS` must be the exact Vercel URL, no trailing slash |
| Frontend calls the old API | Vite baked in the old value | set `VITE_API_BASE_URL`, then **redeploy** |
| OTP email never arrives | SMTP blocked on free tier | set `BREVO_API_KEY` and `BREVO_SENDER_EMAIL` |
| Login works, history empty | fresh database | expected without a Railway dump |
