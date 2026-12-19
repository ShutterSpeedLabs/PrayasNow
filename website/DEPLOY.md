# PrayasNow Website — Deployment Guide

Stack: **Node.js + Express + PostgreSQL**, served on `https://prayasnow.shutterspeedlabs.com`

## 1. Prerequisites on your VPS

- Node.js >= 18 installed
- PostgreSQL >= 14 installed and running
- A domain `prayasnow.shutterspeedlabs.com` pointing to this VPS (DNS A record)
- Nginx (or Caddy) as a reverse proxy with SSL (Let's Encrypt)
- Firebase project `prayasnow-app-c8a0b` with Auth enabled (email/password + Google)

## 2. Create the database & user

```sql
CREATE DATABASE prayasnow;
CREATE USER prayasnow WITH PASSWORD 'your_strong_password';
GRANT ALL PRIVILEGES ON DATABASE prayasnow TO prayasnow;
\connect prayasnow
GRANT ALL ON SCHEMA public TO prayasnow;
```

## 3. Deploy the code

Copy the `website/` folder (everything under `/tmp/opencode/prayasnow-website` or wherever you keep it) to your VPS, e.g. `/var/www/prayasnow`.

```bash
cd /var/www/prayasnow
cp .env.example .env
# Edit .env with your real values (DB password, Firebase creds, API_BASE)
nano .env

npm install --production
```

## 4. Run migrations (create tables)

```bash
npm run migrate
```

This creates `schema_migrations`, `users`, `exams`, `tests`, `questions`, `user_sessions`, `user_attempts`, `user_bookmarks`, `user_notes`, `user_downloads`, `admins`.

## 5. Import content (question banks)

```bash
npm run seed
```

This imports:
- `qt_admin_tool/csv_exports/` — chapter-wise CSVs (your existing content)
- `app/src/main/assets/*.json` — bundled exam packs

You can re-run safely (uses `ON CONFLICT` — updates in place, no duplicates).

## 6. Create the first admin

Set `FIRST_ADMIN_UID` in `.env` to a Firebase UID, or insert manually:

```sql
-- Get the Firebase UID from Firebase Authentication console, then:
INSERT INTO admins (user_id)
SELECT id FROM users WHERE firebase_uid = 'YOUR_FIREBASE_UID';
```

The admin can then manage exams/tests/questions from the website admin panel.

## 7. Run the server

```bash
npm start
```

For production, use a process manager (pm2, systemd) and an Nginx reverse proxy:

**Nginx example** (`/etc/nginx/sites-available/prayasnow`):

```nginx
server {
  listen 80;
  server_name prayasnow.shutterspeedlabs.com;
  return 301 https://$server_name$request_uri;
}

server {
  listen 443 ssl http2;
  server_name prayasnow.shutterspeedlabs.com;

  ssl_certificate /etc/letsencrypt/live/prayasnow.shutterspeedlabs.com/fullchain.pem;
  ssl_certificate_key /etc/letsencrypt/live/prayasnow.shutterspeedlabs.com/privkey.pem;

  location / {
    proxy_pass http://127.0.0.1:3000;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
  }
}
```

Then `sudo certbot --nginx -d prayasnow.shutterspeedlabs.com` and `sudo systemctl reload nginx`.

## 8. Firebase setup

- Firebase Console → `prayasnow-app-c8a0b` → Authentication → Sign-in method: enable Email/Password and Google.
- Project Settings → Service Accounts → generate a new private key → paste into `FIREBASE_PRIVATE_KEY` (keep the `\n` escapes).
- Project Settings → General → Your apps → get `apiKey`, `authDomain`, `appId` for the frontend (these go in `.env` as `FIREBASE_API_KEY`, `FIREBASE_AUTH_DOMAIN`, `FIREBASE_APP_ID`).

## 9. Android app (separate repo)

The Android app still lives in the `PrayasNow` repo. On branch `firebase-web-migration`, the app's repositories will be switched to call `https://prayasnow.shutterspeedlabs.com/api/...` instead of Firestore directly, while keeping Room + outbox for offline use.

The app sends the Firebase ID token as `Authorization: Bearer <token>` on every API call; the website verifies it and isolates data by `firebase_uid`.

## File layout delivered

```
website/
  package.json
  .env.example
  DEPLOY.md            (this file)
  src/
    server.js             # Express API + SPA server
    models/db.js          # PostgreSQL pool
    models/firebase.js    # Firebase Admin SDK
    middleware/auth.js    # verifyIdToken middleware
    migrations/
      run.js              # migration runner
      001_initial_schema.sql
      002_user_data.sql
    seed/
      run.js              # content import from CSV + JSON packs
  public/
    index.html            # SPA shell (Firebase config injected by server)
    js/app.js             # frontend router + UI
```
