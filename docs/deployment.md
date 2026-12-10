# DisasterConnect — Production Deployment Guide

This guide covers deploying the **DisasterConnect** Node.js + PostgreSQL/PostGIS backend on **Render**, **Railway**, or a self-hosted **Docker Compose** VPS, and building a release Android APK pointing to your production HTTPS URL.

---

## 1. Required Environment Variables

All backend configuration is validated at startup by `backend/src/config/env.js`. Never commit `.env` or Firebase private keys to Git.

| Variable | Required | Recommended Production Value | Notes |
| --- | --- | --- | --- |
| `NODE_ENV` | Yes | `production` | Enables production logging and strict config |
| `PORT` | No | `3000` (or platform `$PORT`) | Render/Railway inject `PORT` automatically |
| `LOG_LEVEL` | No | `info` | `error`, `warn`, `info`, `http`, `debug` |
| `CORS_ORIGIN` | Yes | Exact web/admin origin(s), or `*` for mobile-only APIs | Never leave wide open if hosting a browser admin UI |
| `DATABASE_URL` | Yes | `postgres://user:pass@host:5432/disasterconnect` | Must have **PostGIS** enabled |
| `JWT_ACCESS_SECRET` | Yes | Random 64-char hex/base64 string (`>= 32` chars) | Generate via `openssl rand -hex 32` |
| `ACCESS_TOKEN_TTL` | No | `15m` | Short-lived JWT access token |
| `REFRESH_TOKEN_TTL_DAYS` | No | `30` | Refresh token session lifetime |
| `BCRYPT_ROUNDS` | No | `12` | Password hashing cost factor |
| `RATE_LIMIT_MAX` | No | `300` | Global requests per 15-min window per IP |
| `AUTH_RATE_LIMIT_MAX` | No | `20` | Strict auth attempts per 15-min window per IP |
| `UPLOAD_DIR` | Yes | `/var/data/uploads` (Render Disk) or `/app/uploads` | Must point to a **persistent disk** |
| `FIREBASE_SERVICE_ACCOUNT_PATH` | Optional | `/etc/secrets/firebase-service-account.json` | If omitted, API runs normally and skips FCM sends with a startup warning |

### Providing Firebase Service Account JSON in the Cloud
1. Download the service account JSON from **Firebase Console -> Project Settings -> Service accounts -> Generate new private key**.
2. Do **not** commit it into your repository.
3. Upload it using your platform's **Secret Files** feature:
   - **Render**: Service -> **Environment -> Secret Files** -> path `/etc/secrets/firebase-service-account.json`.
   - Set `FIREBASE_SERVICE_ACCOUNT_PATH=/etc/secrets/firebase-service-account.json`.
   - **Railway**: If your Railway plan does not support file mounts, save the JSON into a Base64 variable (e.g., `FIREBASE_SA_B64`) and decode it in a startup command before running migrations/server:
     ```sh
     mkdir -p /tmp/secrets && echo "$FIREBASE_SA_B64" | base64 -d > /tmp/secrets/firebase-sa.json && export FIREBASE_SERVICE_ACCOUNT_PATH=/tmp/secrets/firebase-sa.json && node src/db/migrate.js && node src/server.js
     ```

---

## 2. Option A — Deploy on Render

### Step 1: Provision PostgreSQL with PostGIS
Render's managed PostgreSQL supports PostGIS, or you can attach an external PostgreSQL database with PostGIS enabled (such as **Supabase** or **Neon**).
1. Create a **Render PostgreSQL** instance (note the **Internal Database URL**).
   > **Important PostGIS check**: DisasterConnect's migration `001_init.sql` runs `CREATE EXTENSION IF NOT EXISTS postgis;`.
   > - On **Render PostgreSQL** (PostgreSQL 14+), **Neon** (`CREATE EXTENSION postgis;`), or **Supabase** (PostGIS enabled under Database -> Extensions), verify you can connect with `psql` and run `CREATE EXTENSION IF NOT EXISTS postgis;`.
   > - If your free managed Postgres tier blocks superuser `CREATE EXTENSION`, pre-enable the `postgis` extension in that provider's dashboard (for example, Supabase SQL Editor or Neon console) before running `npm run migrate`.
2. Copy the connection string into `DATABASE_URL`.

### Step 2: Create the Web Service
1. In Render Dashboard, choose **New -> Web Service** and connect your GitHub repository.
2. Configure:
   - **Root Directory**: `backend`
   - **Runtime**: `Docker` (uses `backend/Dockerfile`, which builds a non-root `node:22-bookworm-slim` multi-stage image with `/health` healthcheck) — or **Node** with Build Command `npm ci --omit=dev` and Start Command `node src/server.js`.
   - **Health Check Path**: `/health`
3. Note for `/docs` Swagger UI when building `backend/Dockerfile` in isolation:
   - `backend/docker-compose.yml` mounts `../api/openapi.yaml:/app/openapi.yaml:ro`. When deploying `backend/` alone on Render/Railway, either set Docker build context to the repo root or copy `api/openapi.yaml` into the image if you want `/docs` served in production.

### Step 3: Persistent Disk Warning for `/uploads` (CRITICAL)
> **Warning — Free Tiers Have Ephemeral Filesystems!**
> On Render Free Web Services (and Railway containers without an attached Volume), local files written inside `/app/uploads` are **wiped on every redeploy, container restart, or sleep/wake cycle**. Report photos (up to 10 MB) and videos (up to 100 MB) will return `404 Not Found` after restart unless stored persistently.

To fix this:
- **Render Paid Plan**: Attach a **Render Persistent Disk** mounted at `/var/data/uploads` and set `UPLOAD_DIR=/var/data/uploads`.
- **No Persistent Disk / Free Tier Alternative**: Update `backend/src/middleware/upload.middleware.js` and `reports.service.js` to stream uploads to **Cloudinary**, **Supabase Storage**, or **AWS S3 / Cloudflare R2** and save the resulting CDN `https://...` URL in `report_images.image_url`.

### Step 4: Run Migrations & Seed
Open the Render service **Shell** (or run from your machine against the External Database URL):
```bash
npm run migrate
npm run seed          # Initial accounts, 15 Sylhet facilities, 3 announcements
# OR for presentation data (accounts + 25 Sylhet reports + facilities + announcements):
npm run demo:reset
```

---

## 3. Option B — Deploy on Railway

### Step 1: Provision PostGIS Database
1. Create a new Railway Project -> **Add Service -> Database / Template**.
2. **Important**: Railway's default Postgres template may not include PostGIS pre-installed. Deploy a **PostGIS Docker template** (image `postgis/postgis:17-3.5`) from Railway Templates or add an empty Docker image service running `postgis/postgis:17-3.5` with `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, and a mounted Volume at `/var/lib/postgresql/data`.
3. Copy its internal `DATABASE_URL` into your backend service variables.

### Step 2: Deploy Backend Service
1. Add Service -> GitHub Repo -> set **Root Directory** to `backend` (Builder: Dockerfile -> `backend/Dockerfile`).
2. Attach a **Railway Volume** mounted at `/app/uploads` (prevents uploaded images/videos from disappearing on redeploy!) and set `UPLOAD_DIR=/app/uploads`.
3. Add all environment variables from Section 1 (`JWT_ACCESS_SECRET`, `DATABASE_URL`, `CORS_ORIGIN`, `NODE_ENV=production`, etc.).
4. Generate a public HTTPS domain under **Settings -> Networking**, e.g. `https://disasterconnect-api.up.railway.app`.
5. Run migrations once via Railway CLI or service shell:
   ```bash
   railway run npm run migrate
   railway run npm run seed
   ```

---

## 4. Option C — Self-Hosted VPS with Docker Compose

For a Linux VPS (Ubuntu/Debian with Docker Engine & Compose v2):

```bash
cd backend
cp .env.example .env
# Edit .env with strong POSTGRES_PASSWORD, JWT_ACCESS_SECRET (32+ chars), CORS_ORIGIN, and UPLOAD_DIR=/app/uploads

docker compose -f docker-compose.prod.yml up -d --build
docker compose -f docker-compose.prod.yml exec -T api npm run migrate
docker compose -f docker-compose.prod.yml exec -T api npm run seed
```

Put **Caddy** or **Nginx + Certbot** in front of port `3000` so Android traffic uses HTTPS (`https://api.yourdomain.com/`) and WebSocket (`wss://api.yourdomain.com/`) upgrades are forwarded cleanly to Socket.IO.

---

## 5. Database Backups & Restore

Automated backup scripts are provided under `backend/scripts/`:

- **Linux / macOS**:
  ```bash
  cd backend
  ./scripts/backup-db.sh
  ```
- **Windows PowerShell**:
  ```powershell
  cd backend
  .\scripts\backup-db.ps1
  ```

Backups are saved as gzipped SQL files inside `backend/backups/` (git-ignored) and pruned after 14 days (`KEEP_DAYS=14`).
To restore into a running container:
```bash
gunzip -c backend/backups/disasterconnect_YYYYMMDD_HHMMSS.sql.gz | docker compose exec -T db psql -U postgres -d disasterconnect
```

---

## 6. Building the Android Release APK / AAB

1. Point `RELEASE_API_BASE_URL` in `android-app/gradle.properties` (or pass `-PRELEASE_API_BASE_URL=...`) to your deployed HTTPS URL (always ending with `/`):
   ```powershell
   cd android-app
   .\gradlew.bat assembleRelease -PRELEASE_API_BASE_URL="https://disasterconnect-api.up.railway.app/"
   ```
2. Release builds enable R8 minification (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and `android-app/app/proguard-rules.pro` (keeping Retrofit, Kotlinx Serialization, Room, Socket.IO, `osmdroid`, Firebase, and Play Services Nearby classes safe).
3. Configure Android release signing in Android Studio (**Build -> Generate Signed Bundle / APK**) using a keystore kept outside version control (`*.jks` / `keystore.properties` are already git-ignored).
4. Remember to update the Android app's **Server Settings** dialog only in debug builds — release APKs use `BuildConfig.BASE_URL` directly over HTTPS.
