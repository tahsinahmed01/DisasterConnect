# DisasterConnect

**DisasterConnect** is an offline-first Android disaster response and emergency coordination system built for the **CSE-300 Project Lab**. It enables citizens, approved volunteers, and administrators to report incidents, coordinate field response, locate nearby shelters/hospitals/relief centers, and synchronize updates reliably even under intermittent connectivity.

## Monorepo Structure

| Path | Purpose |
| :--- | :--- |
| `api/` | API contract specifications (`api/openapi.yaml` as the single source of truth for all REST endpoints) |
| `docs/` | System architecture, engineering checklists, test plans, and demo scripts |
| `backend/` | REST & real-time backend service (Node.js, Express, PostgreSQL + PostGIS) |
| `android-app/` | Native Android client (Kotlin, Jetpack Compose, Material 3, Room) |
| `AGENTS.md` | Persistent workspace engineering rules and domain contracts |

## Tech Stack

### Backend (`backend/`)
- **Runtime & Framework**: Node.js, Express
- **Database**: PostgreSQL + PostGIS via `pg` (parameterized SQL queries)
- **Auth & Security**: JWT, `bcrypt`, `zod` input validation, `helmet`, `cors`, `express-rate-limit`, RBAC middleware
- **Uploads, Realtime & Push**: `multer` (local uploads in `backend/uploads/`), `socket.io`, `firebase-admin` (FCM)
- **Observability, Testing & Infra**: `winston`, `jest` + `supertest`, Docker

### Android App (`android-app/`)
- **UI & Architecture**: Kotlin, Jetpack Compose, Material 3, MVVM + Clean Architecture, Navigation Compose
- **DI, Persistence & Sync**: Hilt, Room (local single source of truth), WorkManager, Retrofit
- **Media, Maps & Realtime**: Coil, `osmdroid`, Firebase Cloud Messaging (FCM), Socket.IO client

## Core Architectural Principles

- **Offline-First**: The Android UI reads exclusively from Room. Every local write goes to Room first and synchronizes to the server asynchronously.
- **Idempotent Sync**: Every incident report carries a client-generated UUID (`client_uuid`) enforced as `UNIQUE` on the server so sync retries never create duplicate records.
- **Contract-First API**: `api/openapi.yaml` is the single source of truth for all REST endpoints and is updated alongside any endpoint change.
- **Role-Based Access Control (RBAC)**: Strict JWT and role enforcement across `citizen`, `volunteer` (admin-approved), and `admin` endpoints.
- **Secrets Hygiene**: Credentials and keys are never committed to version control.

## Domain Model Reference

- **Roles**: `citizen`, `volunteer` (requires admin approval), `admin`
- **Report Categories**: `flood`, `fire`, `medical`, `road_blockage`, `missing_person`, `other`
- **Report Statuses**: `submitted`, `under_review`, `assigned`, `in_progress`, `resolved`, `rejected`, `flagged`
- **Android Local Sync States**: `PENDING`, `SYNCING`, `SYNCED`, `FAILED`
- **Facility Types**: `shelter`, `hospital`, `relief_center`
- **Standard Error Envelope**:
  ```json
  {
    "error": {
      "code": "STRING_CODE",
      "message": "human readable"
    }
  }
  ```

## Backend Quick Start (Docker)

Prerequisites: Docker Desktop. All commands run from `backend/`.

```powershell
cd backend
Copy-Item .env.example .env          # then set POSTGRES_PASSWORD and JWT_ACCESS_SECRET
docker compose up -d --build         # PostgreSQL 17 + PostGIS 3.5 and the API on http://localhost:3000
docker compose exec api npm run migrate
docker compose exec api npm run seed
Invoke-RestMethod http://localhost:3000/health
```

- API contract: [`api/openapi.yaml`](api/openapi.yaml)
- Postman collection: [`backend/tests/postman_collection.json`](backend/tests/postman_collection.json) (run after seeding; login requests store tokens automatically)
- PostgreSQL is exposed on `localhost:5433` for local inspection; uploads are stored in the `uploads` Docker volume and served from `/uploads/<file>`.
- Logs: `docker compose logs -f api`. Reset everything (including data): `docker compose down -v`.

### Seeded Development Accounts

Created by `npm run seed` (idempotent; re-running resets these passwords). **Development only — never use in production.**

| Role | Email | Password | Approved |
| :--- | :--- | :--- | :--- |
| `admin` | `admin@disasterconnect.dev` | `Admin@12345` | yes |
| `volunteer` | `volunteer@disasterconnect.dev` | `Volunteer@123` | yes |
| `volunteer` | `pending.volunteer@disasterconnect.dev` | `Volunteer@123` | **no** (blocked from responder endpoints with 403 `VOLUNTEER_NOT_APPROVED`) |
| `citizen` | `citizen1@disasterconnect.dev` | `Citizen@123` | yes |
| `citizen` | `citizen2@disasterconnect.dev` | `Citizen@123` | yes |

The seed also creates two sample reports: a `flood` report by `citizen1` assigned to the approved volunteer, and an unassigned `road_blockage` report by `citizen2`. Passwords can be overridden with `SEED_ADMIN_PASSWORD`, `SEED_VOLUNTEER_PASSWORD` and `SEED_CITIZEN_PASSWORD` in `backend/.env`.

## Environment & Secrets Configuration

All secret and environment-specific files are excluded via `.gitignore` and must be configured locally:

- **Backend**: Copy `backend/.env.example` to `backend/.env` once initialized and supply local database, JWT, and service configuration values.
- **Firebase Admin SDK**: Place the Firebase service-account JSON file locally (git-ignored) and reference it via backend environment configuration.
- **Android FCM**: Place `google-services.json` inside the Android app module locally (git-ignored).
