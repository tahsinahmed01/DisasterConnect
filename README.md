# DisasterConnect

**Offline-first Android disaster reporting, community SOS dispatch, and geospatial volunteer coordination platform** built for **CSE-300 Project Lab**.

- **Team**: Shakibul Alam Tanvir & Tahsin Ahmed
- **Stack**: Node.js + Express + PostgreSQL/PostGIS + Socket.IO + FCM | Kotlin + Jetpack Compose + Material 3 + Room + WorkManager + osmdroid + Nearby Connections

---

## Architecture Overview

```mermaid
flowchart LR
    subgraph Android["Android Client (Kotlin + Jetpack Compose)"]
        UI["Role-Based UI\nCitizen / Volunteer / Admin"]
        Room["Room Local DB\n(Single Source of Truth)"]
        WM["WorkManager SyncWorker\n(Idempotent Batch Sync)"]
        SMS["Offline SMS SOS\n(ACTION_SENDTO)"]
        P2P["Nearby P2P SOS\n(Bluetooth / Wi-Fi Direct)"]
        OSM["osmdroid Map +\nGoogle Maps Directions"]
    end

    subgraph Backend["Node.js + Express API (:3000)"]
        REST["REST API + Swagger (/docs)\nAuth, Reports, Facilities, Sync, Admin"]
        WS["Socket.IO Server\n(report:created / report:status_changed)"]
        FCM["Firebase Admin SDK\n(Push Notifications)"]
        Cron["Priority Engine\n(Category + Age + 500m Cluster)"]
        Files["Media Uploads\n(10 MB Photos / 100 MB Videos)"]
    end

    subgraph Data["PostgreSQL 17 + PostGIS 3.5"]
        PG["Users, Reports (GEOGRAPHY),\nStatus History, Facilities, Assignments"]
    end

    UI --> Room
    Room --> WM
    UI --> SMS
    UI --> P2P
    UI --> OSM
    WM -- "HTTPS/HTTP + JWT Bearer" --> REST
    REST <--> PG
    REST --> Files
    REST --> WS
    REST --> FCM
    WS -. "Realtime Events" .-> UI
    FCM -. "Background Push" .-> UI
    Cron --> PG
```

---

## Key Capabilities

- **Offline-First Citizen Reporting**: Every report writes immediately to Room (`PENDING`) with a client-generated `client_uuid` and syncs via `WorkManager` when connectivity returns (`POST /sync/reports`, transaction-isolated and duplicate-proof).
- **True Zero-Internet Emergency Fallbacks**:
  - **Offline SMS SOS**: Generates a compact GPS-linked SOS SMS via the native SMS composer (`ACTION_SENDTO`, zero restricted permissions).
  - **Nearby P2P SOS Broadcast**: Uses Google Play Services Nearby Connections (`Strategy.P2P_CLUSTER`) so offline citizens can broadcast SOS payloads over Bluetooth/Wi-Fi Direct to nearby volunteers' **Offline SOS Radar**, which syncs to the server once back online.
- **Rich Evidence Media**: Up to **5 files per report** — compressed images up to **10 MB** (`JPEG`, `PNG`, `WebP`) and videos up to **100 MB** (`MP4`, `MOV`, `WebM`) streamed cleanly with HTTP Range playback support.
- **Geospatial Facilities & Turn-by-Turn Navigation**: PostGIS `ST_DWithin` / `ST_Distance` nearby lookup (`shelter`, `hospital`, `relief_center`) cached in Room, plotted on `osmdroid`, with **Call** and **Directions** (opening Google Maps route navigation).
- **Responder Dispatch & Priority Engine**: Role-based navigation (`citizen`, `volunteer`, `admin`), atomic SQL `POST /reports/:id/accept` (`409 Conflict` against double-accept), automatic duplicate flagging within 100 m / 30 min, background priority recalculation, Socket.IO real-time updates, and FCM alerts.
- **Admin Dashboard & Analytics**: Flag/priority overrides, user role/volunteer approval, disaster announcements, and `GET /admin/stats` charts (14-day counts, category breakdown, response & resolution times, top hotspots).

---

## Project Layout

```text
DisasterConnect/
├── api/
│   └── openapi.yaml              # Single source of truth for REST contracts & Swagger UI
├── backend/                      # Express API, PostgreSQL/PostGIS migrations, Jest tests
│   ├── src/
│   ├── scripts/                  # DB backup scripts (backup-db.sh, backup-db.ps1)
│   ├── Dockerfile                # Multi-stage production container
│   └── docker-compose.prod.yml   # Production Compose stack
├── android-app/                  # Kotlin Jetpack Compose Android application
└── docs/                         # Deployment, Demo Script, Performance, Test Plan, Usability
```

---

## Local Development Setup

### Prerequisites
- **Docker Desktop** (for PostgreSQL 17 + PostGIS 3.5 and backend container)
- **Node.js 22+** (optional locally if running inside Docker, recommended for `npm test`)
- **Android Studio** (JDK 17 bundled at `C:\Program Files\Android\Android Studio\jbr`)
- Android Emulator or physical Android device (minSdk 26 / targetSdk 36)

### 1. Start the Backend (Docker)
```powershell
cd backend
Copy-Item .env.example .env
docker compose up -d --build
```
Run migrations + full demo dataset (5 accounts, 15 Sylhet facilities, 3 announcements, 25 realistic emergency reports):
```powershell
docker compose exec -T api npm run demo:reset
```
Verify the API & interactive Swagger docs:
- Health check: `http://localhost:3000/health`
- Interactive Swagger UI: [`http://localhost:3000/docs`](http://localhost:3000/docs)

> Optional Push Notifications: Place your Firebase Admin service account JSON at the path configured by `FIREBASE_SERVICE_ACCOUNT_PATH` inside `backend/.env`, and place `google-services.json` inside `android-app/app/`. If omitted, the backend logs a warning and degrades gracefully without crashing.

### 2. Build & Run the Android App
1. Open `android-app/` in Android Studio or build via CLI:
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   cd android-app
   .\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
   ```
2. **Connecting Device / Emulator Without Rebuilding**:
   - **Android Emulator**: Automatically defaults to `http://10.0.2.2:3000/`.
   - **Physical Phone over USB**: Run `adb reverse tcp:3000 tcp:3000` (auto-defaults to `http://127.0.0.1:3000/`).
   - **Same Wi-Fi / Deployed Server (Debug builds)**: Tap **Server Settings** on the Login screen to select a preset or enter `http://<YOUR_LAN_IP>:3000/` or `https://.../`.

---

## Demo Accounts (Seeded by `npm run seed` & `npm run demo:reset`)

| Role | Email | Password | Status |
| --- | --- | --- | --- |
| **Admin** | `admin@disasterconnect.dev` | `Admin@12345` | Approved Admin |
| **Approved Volunteer** | `volunteer@disasterconnect.dev` | `Volunteer@123` | Approved Responder |
| **Pending Volunteer** | `pending.volunteer@disasterconnect.dev` | `Volunteer@123` | Pending Admin Approval |
| **Citizen 1** | `citizen1@disasterconnect.dev` | `Citizen@123` | Active Citizen |
| **Citizen 2** | `citizen2@disasterconnect.dev` | `Citizen@123` | Active Citizen |

> For emulator GPS testing around Sylhet, run: `adb emu geo fix 91.8687 24.8949`

---

## Verification & Test Commands

### Backend Tests (Jest + Supertest + PostGIS)
```powershell
cd backend
npm test
```

### Android Unit Tests & Build
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
cd android-app
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

### Database Backup
```powershell
cd backend
.\scripts\backup-db.ps1
# On Linux/macOS: ./scripts/backup-db.sh
```

---

## Documentation Index
- [`api/openapi.yaml`](api/openapi.yaml) — Full OpenAPI 3.0 specification (served live at `/docs`)
- [`docs/demo-script.md`](docs/demo-script.md) — 5-minute live presentation walkthrough
- [`docs/deployment.md`](docs/deployment.md) — Render, Railway, Docker Prod & Backup guide
- [`docs/performance.md`](docs/performance.md) — PostGIS `EXPLAIN ANALYZE` query plans & indexes
- [`docs/test-plan.md`](docs/test-plan.md) — Automated & manual verification coverage
- [`docs/offline-test.md`](docs/offline-test.md) — Airplane-mode & P2P SOS verification steps
- [`docs/usability-report.md`](docs/usability-report.md) — 5-tester human usability evaluation template

---

> **Safety Disclaimer**: *This app does not replace official emergency services.* In life-threatening emergencies, always dial national emergency responders directly (e.g., `999` in Bangladesh).
