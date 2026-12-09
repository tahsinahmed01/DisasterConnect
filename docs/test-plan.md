# DisasterConnect Test Plan (`docs/test-plan.md`)

Comprehensive verification plan covering automated backend tests, Postman collection checks, Android JVM unit tests, Android instrumented Room & Compose UI tests, and manual E2E verification.

---

## 1. Backend Automated Tests (Jest + Supertest)

Run from `backend/` (requires Docker `db` running on port `5433`, migrations applied via `npm run migrate`, and development seed via `npm run seed`):

```powershell
Set-Location "c:\Anti gravity\Project300\DisasterConnect\backend"
npm test
```

| Suite | File | Scope Covered | Result |
| --- | --- | --- | --- |
| Full Flow & Analytics | [full-flow.test.js](file:///c:/Anti%20gravity/Project300/DisasterConnect/backend/tests/integration/full-flow.test.js) | Register/login, refresh rotation & replay rejection, logout (`204`), duplicate `client_uuid` idempotency, citizen/pending-volunteer/approved-volunteer/admin RBAC, `GET /admin/stats` (14-day counts, response/resolution minutes, active approved volunteers, top 5 grid areas), `GET /docs/` & `GET /docs.json` | Passed |
| Responder & Concurrency | [responder.test.js](file:///c:/Anti%20gravity/Project300/DisasterConnect/backend/tests/integration/responder.test.js) | `GET /reports` filters (`category`, `near`) & priority sorting, concurrent `POST /reports/:id/accept` (`200` + `409`), manual `priority_overridden` flag preservation, `GET /admin/stats` baseline | Passed |
| Offline Batch Sync | [sync.test.js](file:///c:/Anti%20gravity/Project300/DisasterConnect/backend/tests/integration/sync.test.js) | `POST /sync/reports` idempotent replay (zero duplicates), mixed valid/duplicate/invalid batch handling, duplicate detection v1 | Passed |
| Push Notifications | [notifications.test.js](file:///c:/Anti%20gravity/Project300/DisasterConnect/backend/tests/integration/notifications.test.js) | `POST /users/me/device-token` deduplication & reassignment, Firebase graceful fallback when service account key is omitted | Passed |
| Priority & Transitions Unit | [priority.test.js](file:///c:/Anti%20gravity/Project300/DisasterConnect/backend/tests/unit/priority.test.js) | Category base weights, age & cluster bonus caps, role-based status transition matrix | Passed |

Observed total: **5 suites passed, 17 tests passed**.

---

## 2. Postman Collection Verification

- File: [postman_collection.json](file:///c:/Anti%20gravity/Project300/DisasterConnect/backend/tests/postman_collection.json) (`DisasterConnect - Complete API (Phases 1-4)`)
- Covers: `/health`, Auth (`/register`, `/login`, `/refresh`, `/logout`), Users (`/me`, `/me/device-token`), Reports (`POST`, `/mine`, `/assigned`, `/:id`, `/:id/images`, `/:id/status`), Duplicate Detection, Facilities (`/facilities`, `/facilities/nearby`), Announcements, Admin (users, flag, priority, facilities/announcements CRUD, `/admin/stats`), Phase 3/4 Sync/Push/Responder (`/sync/reports`, `GET /reports`, `POST /reports/:id/accept`), and OpenAPI (`/docs.json`).
- Interactive Swagger UI: `http://localhost:3000/docs/` (HTTP `200`) backed by [openapi.yaml](file:///c:/Anti%20gravity/Project300/DisasterConnect/api/openapi.yaml).

---

## 3. Android JVM Unit Tests

Run from `android-app/`:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
Set-Location "c:\Anti gravity\Project300\DisasterConnect\android-app"
.\gradlew.bat testDebugUnitTest --no-daemon
```

| Test Class | File | Cases Verified | Result |
| --- | --- | --- | --- |
| `ServerConfigAndInterceptorTest` | [ServerConfigAndInterceptorTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/test/java/com/disasterconnect/core/network/ServerConfigAndInterceptorTest.kt) | Emulator vs Samsung A52s detection, URL normalization, OkHttp base URL rewriting | 4/4 Passed |
| `ApiErrorParserTest` | [ApiErrorParserTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/test/java/com/disasterconnect/data/remote/ApiErrorParserTest.kt) | Standard backend error envelope & validation error parsing | 2/2 Passed |
| `DomainMappersTest` | [DomainMappersTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/test/java/com/disasterconnect/data/remote/DomainMappersTest.kt) | `UserDto`, `ReportDto`, `FacilityDto`, `AnnouncementDto`, `StatusHistoryEntryDto`, and Phase 4 `AdminStatsDto` mapping | 4/4 Passed |
| `AdminStatsViewModelTest` | [AdminStatsViewModelTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/test/java/com/disasterconnect/ui/admin/AdminStatsViewModelTest.kt) | Initial load success, network error state, recovery on `refresh()` | 2/2 Passed |
| `LoginViewModelTest` | [LoginViewModelTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/test/java/com/disasterconnect/ui/auth/LoginViewModelTest.kt) | Email/password validation, `loginSuccess` emission, error state, debug server settings | 4/4 Passed |
| `TimestampFormatterTest` | [TimestampFormatterTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/test/java/com/disasterconnect/ui/components/TimestampFormatterTest.kt) | ISO-8601 timestamp & distance formatting | 3/3 Passed |
| `StartupDestinationTest` | [StartupDestinationTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/test/java/com/disasterconnect/ui/navigation/StartupDestinationTest.kt) | Role & approval startup routing (`citizen`, `pending volunteer`, `approved volunteer`, `admin`) + coordinate clamping | 2/2 Passed |

Observed total: **7 suites, 21 JVM unit tests passed (0 failures, 0 skipped)**.

---

## 4. Android Instrumented Tests (Room DAO & Compose UI)

Run with an attached Android device or emulator:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
Set-Location "c:\Anti gravity\Project300\DisasterConnect\android-app"
.\gradlew.bat connectedDebugAndroidTest --no-daemon
```

Executed on **Samsung Galaxy A52s (`SM-A528B`, Android 14)**:

| Test Class | File | Cases Verified | Result |
| --- | --- | --- | --- |
| `ReportDaoInstrumentedTest` | [ReportDaoInstrumentedTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/androidTest/java/com/disasterconnect/data/local/ReportDaoInstrumentedTest.kt) | `observeReportsByUserId` ordering, oldest-first `PENDING`/`FAILED` queue query + `resetReportForRetry`, responder feed priority ordering, pending `ReportImageEntity` lifecycle | 3/3 Passed |
| `DisasterConnectUiTest` | [DisasterConnectUiTest.kt](file:///c:/Anti%20gravity/Project300/DisasterConnect/android-app/app/src/androidTest/java/com/disasterconnect/ui/DisasterConnectUiTest.kt) | `LoginContent` + Server Settings dialog, `CreateReportContent` category/submit flow, `MyReportsContent` `PENDING`/`SYNCING`/`SYNCED`/`FAILED` badges + `Retry` action, `AdminStatsContent` metrics & Category Bar Chart | 4/4 Passed |

Observed total on `SM-A528B - 14`: **7/7 instrumented tests passed (0 failed, 0 skipped)**.

---

## 5. Manual E2E & Hardware Verification Checklists

- Day 1 Auth & Report E2E: [integration-checklist.md](file:///c:/Anti%20gravity/Project300/DisasterConnect/docs/integration-checklist.md)
- Airplane-mode Offline Sync & Kill-Mid-Sync: [offline-test.md](file:///c:/Anti%20gravity/Project300/DisasterConnect/docs/offline-test.md)
- Performance & Indexing Audit: [performance.md](file:///c:/Anti%20gravity/Project300/DisasterConnect/docs/performance.md)
