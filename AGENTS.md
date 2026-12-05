---
description: Persistent engineering rules, monorepo layout, domain enums, and hard constraints for DisasterConnect (CSE-300 Project Lab).
---

# DisasterConnect Workspace Rules

Role: Senior full-stack engineer building **DisasterConnect**, an Android disaster response and emergency coordination system (CSE-300 Project Lab).

## Monorepo Layout

- `api/openapi.yaml` — Single source of truth for all REST endpoints
- `docs/` — Architecture, checklists, test plans, demo script
- `backend/` — Node.js, Express, PostgreSQL + PostGIS via `pg`, JWT, `bcrypt`, `zod`, `helmet`, `cors`, `express-rate-limit`, `multer`, `socket.io`, `firebase-admin`, `winston`, `jest` + `supertest`, Docker
- `android-app/` — Kotlin, Jetpack Compose, Material 3, MVVM + Clean Architecture, Hilt, Retrofit, Room, WorkManager, Coil, Navigation Compose, `osmdroid`, FCM, Socket.IO client

## Domain Enums & Contracts

- **Roles**: `citizen`, `volunteer` (requires admin approval), `admin`
- **Report categories**: `flood`, `fire`, `medical`, `road_blockage`, `missing_person`, `other`
- **Report statuses**: `submitted`, `under_review`, `assigned`, `in_progress`, `resolved`, `rejected`, `flagged`
- **Local Android-only sync states**: `PENDING`, `SYNCING`, `SYNCED`, `FAILED`
- **Facility types**: `shelter`, `hospital`, `relief_center`
- **Standard error format everywhere**:
  ```json
  { "error": { "code": "STRING_CODE", "message": "human readable" } }
  ```

## Hard Engineering Rules

1. **Offline-first**: Android UI reads ONLY from Room. Every write goes to Room first, then syncs to the server.
2. **Idempotent sync**: Every report carries a client-generated UUID (`client_uuid`), `UNIQUE` on the server, so retries never create duplicates.
3. **Secrets**: Never commit secrets. Use `.env` + `.env.example` on backend; `google-services.json` and Firebase service-account keys stay git-ignored.
4. **Security**: Validate all server input with `zod`, hash passwords with `bcrypt`, use parameterized SQL only, enforce JWT + RBAC in middleware.
5. **Contract discipline**: Whenever an endpoint changes, update `api/openapi.yaml` in the same step.
6. **Up-to-date dependencies**: Use `context7-mcp` before adding or upgrading libraries/Gradle dependencies to avoid outdated versions.
7. **Android UI verification**: For Android UI work, add `@Preview` functions and verify with `compose-preview` and `android-cli` / `android-device-hub` where appropriate.
8. **Verification & completeness**: Verify every task builds and runs before finishing. Leave zero TODO stubs for required features.
9. **Simplicity**: Keep code clean, simple, and readable without unnecessary abstractions.
10. **Manual steps**: When a manual step is required (accounts, keys, downloads), stop and list the exact steps clearly instead of guessing.
