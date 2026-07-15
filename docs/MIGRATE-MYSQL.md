# Move MySQL from Railway → Aiven (keep all data)

This keeps your **users**, interviews, resumes, and OTPs.  
Recommended free host: **[Aiven Free MySQL](https://aiven.io/free-mysql-database)** (always free, no monthly credit like Railway).

---

## What you will move

| Table | Contents |
|-------|----------|
| `users` | Registered accounts |
| `interview` | Mock interview history |
| `resume` | Uploaded resume text |
| `otp_verifications` | OTP records |

---

## Overview

```
1. Create free Aiven MySQL
2. Export data from Railway (backup)
3. Import backup into Aiven
4. Update Render environment variables
5. Redeploy / test live site
6. (Optional) Pause Railway MySQL to stop burning credits
```

**Do not delete Railway until you confirm the live site works with Aiven.**

---

## Step 1 — Create free Aiven MySQL

1. Go to https://aiven.io/free-mysql-database  
2. Sign up (Google/GitHub is fine) — **no credit card needed**  
3. Create a new **MySQL** service  
4. Choose plan: **Free**  
5. Wait until status is **Running**  
6. Open the service → **Overview** / **Connection information**  
7. Copy these (you will need them):

| Field | Example |
|-------|---------|
| Host | `mysql-xxxxx.aivencloud.com` |
| Port | `12345` (not always 3306) |
| User | `avnadmin` |
| Password | (show/copy) |
| Database | `defaultdb` |

Also enable / note **SSL** — Aiven usually requires SSL.

---

## Step 2 — Export from Railway (backup)

### Option A — Railway Query / Console (easiest if mysqldump not installed)

1. Railway → MySQL → **Data** or **Query**  
2. If Railway offers **Backup / Download**, use that  
3. Or use Option B below from your PC

### Option B — From your Windows PC (recommended)

1. Railway → MySQL → **Variables**  
2. Copy from **`MYSQL_PUBLIC_URL`** (public host + port), e.g.:

```text
mysql://root:PASSWORD@hayabusa.proxy.rlwy.net:49173/railway
```

3. Install MySQL client if needed:
   - Download **MySQL Community Server** (includes `mysqldump`)  
   - Or use **MySQL Workbench** (GUI import/export)

4. In PowerShell (replace with your Railway values):

```powershell
mysqldump -h hayabusa.proxy.rlwy.net -P 49173 -u root -p railway --single-transaction --routines --triggers > E:\AI-Mock-Interview-Platform\railway-backup.sql
```

- Enter password when asked (from `MYSQLPASSWORD`)  
- Do **not** put the password in the command if you can avoid it  

5. Check the file exists and is not empty:

```powershell
Get-Item E:\AI-Mock-Interview-Platform\railway-backup.sql
```

Keep this file safe — it is your backup.

### Option C — MySQL Workbench (GUI)

1. Connect to Railway using public host/port/user/password  
2. **Server** → **Data Export**  
3. Select database `railway`  
4. Export to self-contained `.sql` file  
5. Save as `railway-backup.sql`

---

## Step 3 — Import into Aiven

### With mysqldump / mysql CLI

```powershell
mysql -h YOUR_AIVEN_HOST -P YOUR_AIVEN_PORT -u avnadmin -p defaultdb --ssl-mode=REQUIRED < E:\AI-Mock-Interview-Platform\railway-backup.sql
```

### With MySQL Workbench

1. Connect to Aiven (host, port, user, password, SSL = Required)  
2. **Server** → **Data Import**  
3. Choose your `railway-backup.sql`  
4. Target schema: `defaultdb`  
5. Start import  
6. Verify:

```sql
SHOW TABLES;
SELECT COUNT(*) FROM users;
SELECT id, name, email, created_at FROM users LIMIT 20;
```

You should see the same users as on Railway.

---

## Step 4 — Update Render (point backend to Aiven)

1. Go to [render.com](https://render.com) → `interview-ai-api` → **Environment**  
2. Edit these 3 variables:

| Key | New value |
|-----|-----------|
| `SPRING_DATASOURCE_URL` | See format below |
| `SPRING_DATASOURCE_USERNAME` | Aiven user (often `avnadmin`) |
| `SPRING_DATASOURCE_PASSWORD` | Aiven password |

**JDBC URL format for Aiven:**

```text
jdbc:mysql://YOUR_AIVEN_HOST:YOUR_AIVEN_PORT/defaultdb?sslMode=REQUIRED&allowPublicKeyRetrieval=true&serverTimezone=UTC
```

Example:

```text
jdbc:mysql://mysql-xxxxx.aivencloud.com:12345/defaultdb?sslMode=REQUIRED&allowPublicKeyRetrieval=true&serverTimezone=UTC
```

3. **Save** → wait for redeploy (or **Manual Deploy**)

---

## Step 5 — Test live app

1. Open: `https://interview-ai-api-as8s.onrender.com/hello`  
   → should show `Welcome to InterviewAI`

2. Open your Vercel site → **Login** with an existing account  
   → should work with the same password

3. Register a new test user (OTP)  
   → should save into Aiven

4. Optional check in Aiven SQL:

```sql
SELECT COUNT(*) FROM users;
```

---

## Step 6 — Stop Railway billing (only after tests pass)

When live site works on Aiven:

1. Railway → MySQL service → **Settings**  
2. **Pause** or **Delete** the service  

Pausing stops credit use.  
Keep your `railway-backup.sql` for a few weeks as safety.

---

## If something goes wrong

| Problem | Fix |
|---------|-----|
| Import fails / table exists | Drop tables on Aiven empty DB first, or import into fresh service |
| Render can’t connect | Check SSL in URL (`sslMode=REQUIRED`), host, port, password |
| Login works but empty history | Wrong database imported, or old empty DB — re-import backup |
| SSL error | Add `?sslMode=REQUIRED` to JDBC URL |
| Still using Railway | Confirm Render env vars were saved and service redeployed |

**Rollback:** Put Railway URL/user/password back on Render → redeploy.

---

## Important notes

1. **Never commit** `railway-backup.sql` to GitHub (it has user emails/data).  
   Add it to `.gitignore` if you save it in the project folder.

2. Aiven free may **power off after long inactivity** (they email you).  
   Still better than Railway’s monthly **$ credit** running out mid-month.

3. Your app uses `ddl-auto=update`, so schema is fine; **data** only comes from the dump/import.

4. After migration, recruiters use the **same Vercel link** — no need to change application forms.

---

## Checklist

- [ ] Aiven Free MySQL created  
- [ ] `railway-backup.sql` exported and verified  
- [ ] Import into Aiven successful (`SELECT COUNT(*) FROM users`)  
- [ ] Render env vars updated  
- [ ] `/hello` works  
- [ ] Login with old account works  
- [ ] New register/OTP works  
- [ ] Railway paused/deleted  
- [ ] Backup file kept offline (not on GitHub)
