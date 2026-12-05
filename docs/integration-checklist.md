# DisasterConnect — Day 1 End-to-End Integration Checklist

This checklist verifies the end-to-end integration between the **Android client (`android-app/`)**, the **Node.js/Express backend (`backend/`)**, and **PostgreSQL + PostGIS (`backend-db-1`)**, strictly following [`api/openapi.yaml`](../api/openapi.yaml).

---

## 1. Prerequisites

1. **Docker Desktop** running with backend services up:
   ```powershell
   cd "c:\Anti gravity\Project300\DisasterConnect\backend"
   docker compose up -d
   ```
2. **Android SDK & Emulator** (`Medium_Phone_API_37.0` or any API 26+ Google APIs AVD) booted and visible via `adb devices`.
3. **API Base URL**: `BuildConfig.API_BASE_URL` in `android-app/app/build.gradle.kts` set to `"http://10.0.2.2:3000/"` (emulator host loopback) with cleartext permitted for `10.0.2.2` in `network_security_config.xml`.
4. **Fresh app build & unit tests**:
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   cd "c:\Anti gravity\Project300\DisasterConnect\android-app"
   .\gradlew.bat assembleDebug testDebugUnitTest --no-daemon
   ```
   - **Expected**: `BUILD SUCCESSFUL` and all unit tests pass (`ApiErrorParserTest`, `DomainMappersTest`, `TimestampFormatterTest`).

---

## 2. Contract & Audit Summary (Phase 1)

| Component | Verified Against `api/openapi.yaml` | Notes |
| :--- | :--- | :--- |
| Auth DTOs (`RegisterRequestDto`, `LoginRequestDto`, `RefreshRequestDto`, `AuthTokensDto`) | `POST /auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout` | Exact snake_case field match (`access_token`, `refresh_token`, `token_type`, `expires_in`, `is_approved`, `created_at`). |
| User DTOs (`UserDto`, `UpdateMeRequestDto`) | `GET /users/me`, `PUT /users/me` | Nullable `phone` preserved (`explicitNulls = true`) so `phone = null` clears the field. |
| Report DTOs (`CreateReportRequestDto`, `ReportDto`, `ReportDetailDto`, `ReportListDto`, `StatusHistoryEntryDto`, `ReportImageDto`) | `POST /reports`, `GET /reports/mine`, `GET /reports/{id}` | Idempotent `client_uuid`, nullable `assigned_volunteer_id` / `changed_by` / `old_status` / `note`, `status_history` array. |
| Error Envelope (`ApiErrorResponse`) | `{ "error": { "code", "message" } }` | Handles `400`, `401`, `403`, `404`, `409`, `413`, `415`, `429`, `503`, and network `IOException`. |
| OkHttp Timeouts (`NetworkModule`) | Cold Docker + emulator tolerance | `connectTimeout = 30s`, `readTimeout = 45s`, `writeTimeout = 30s`. |
| ISO-8601 Timestamp Formatting (`TimestampFormatter`) | `pg` `...Z` and PostgreSQL `json_build_object` `...+00:00` | Parsed via `Instant.parse` / `OffsetDateTime.parse` with raw fallback. |
| 401 Token Refresh (`TokenAuthenticator`) | Single-use rotated refresh tokens | Synchronized single retry (`responseCount < 2`), saves new tokens + updates `UserDao`, clears session and redirects to Login on failure. |

---

## 3. Reproducible Manual Test Steps & Expected Outcomes

### Test 1 — Backend Health Check
- **Steps**:
  ```powershell
  Invoke-WebRequest -UseBasicParsing -Uri "http://127.0.0.1:3000/health" -TimeoutSec 10 | Select-Object -ExpandProperty Content
  ```
- **Expected Outcome**:
  - HTTP `200 OK` returning `{"status":"ok","database":"ok"}`.

### Test 2 — Clean Install & Startup Session Redirect
- **Steps**:
  1. Install the debug APK and clear local app state:
     ```powershell
     adb install -r "c:\Anti gravity\Project300\DisasterConnect\android-app\app\build\outputs\apk\debug\app-debug.apk"
     adb shell pm clear com.disasterconnect
     adb shell am start -n "com.disasterconnect/.MainActivity"
     ```
- **Expected Outcome**:
  - App displays `"Checking session..."` briefly and navigates to **`LoginScreen`** because `TokenStore` is empty.
  - Safety disclaimer banner `"This app does not replace official emergency services."` is clearly visible.

### Test 3 — User Registration (`POST /auth/register` -> `POST /auth/login`)
- **Steps**:
  1. On `LoginScreen`, tap **Don't have an account? Register**.
  2. First test client validation: tap **Register** with blank fields or invalid email / `< 8` char password.
  3. Enter valid **Full Name** (`DayOne Tester`), unique **Email**, optional **Phone** (or blank), **Password** (≥ 8 chars), select **Citizen**, and tap **Register**.
- **Expected Outcome**:
  - Invalid inputs show clear validation banners without hitting the network.
  - Valid registration logs `POST /auth/register 201` followed by `POST /auth/login 200` on `backend-api-1`.
  - App navigates to **`HomeScreen`** showing `"Welcome, DayOne Tester"`, `"Role: Citizen"`, the red **Report Emergency** button, and the safety disclaimer.

### Test 4 — Profile View, Rotation Persistence & Logout (`GET /users/me`, `PUT /users/me`, `POST /auth/logout`)
- **Steps**:
  1. On `HomeScreen`, tap **My Profile & Account** (or the top-right Profile icon).
  2. Edit **Full Name** or **Phone** and rotate the emulator screen before saving.
  3. Tap **Save Changes**, then tap **Log Out**.
- **Expected Outcome**:
  - Unsaved edits survive screen rotation (`SavedStateHandle`).
  - **Save Changes** calls `PUT /users/me` (`200 OK`), updates Room `UserEntity`, and shows `"Profile updated."`.
  - **Log Out** calls `POST /auth/logout` (`204 No Content`), clears encrypted `TokenStore` + Room tables, and returns to `LoginScreen`.

### Test 5 — Login & Startup Session Persistence (`POST /auth/login`)
- **Steps**:
  1. On `LoginScreen`, enter the registered email and password and tap **Sign In**.
  2. Verify arrival on `HomeScreen`.
  3. Force-stop or swipe-kill the app from Recents, then reopen `DisasterConnect`.
- **Expected Outcome**:
  - `backend-api-1` logs `POST /auth/login 200`.
  - On relaunch, `StartupViewModel` validates the stored token via `GET /users/me` (`200 OK`) and lands directly on **`HomeScreen`** without prompting for login.

### Test 6 — Online Emergency Report Submission (`POST /reports`)
- **Steps**:
  1. On `HomeScreen`, tap **Report Emergency**.
  2. Select a category (e.g. **Fire**), enter a description ≥ 10 characters (`"Day1 fire near Sylhet market"`), verify coordinates (`24.8949`, `91.8687`), and tap **Submit Emergency Report**.
- **Expected Outcome**:
  - Report is inserted into Room first (`PENDING`) with a generated `client_uuid`.
  - `backend-api-1` logs `POST /reports 201` followed by `GET /reports/{id} 200`.
  - App navigates to **`ReportDetailScreen`** showing **`SYNCED`** badge, **`Submitted`** status, formatted `Created` timestamp, `Client UUID`, `Server ID`, and `Status History` (`Submitted • ... — Report submitted`).

### Test 7 — My Reports Room-Only Feed
- **Steps**:
  1. Navigate back to `HomeScreen` and tap **My Reports**.
- **Expected Outcome**:
  - **`MyReportsScreen`** reads exclusively from Room `Flow` and lists the submitted **Fire** report card with description snippet, **`SYNCED`** badge, and **`Submitted`** status chip.
  - Tapping the Refresh icon in the top bar calls `GET /reports/mine` (`200 OK`) and keeps Room synchronized.

### Test 8 — Offline-First Submission, Idempotent Sync & 401 Token Refresh
- **Steps**:
  1. Enable **Airplane Mode** on the emulator.
  2. Tap **Report Emergency**, submit a new report, and open **My Reports**.
  3. Disable **Airplane Mode** and tap **Refresh** in **My Reports** (or **Retry Sync Now** in **Report Detail**).
- **Expected Outcome**:
  - While offline, the report saves immediately to Room with **`PENDING`** badge (`"Offline — queued for sync"`), with zero data loss.
  - Once online, sync sends the same `client_uuid` via `POST /reports` (`201` on first server receipt, `200` on idempotent replay — never creating duplicates) and updates the Room badge to **`SYNCED`**.
  - If the 15-minute access token has expired, `TokenAuthenticator` transparently calls `POST /auth/refresh` (`200 OK`), rotates both tokens, updates Room `UserEntity`, and retries the failed request automatically.

### Test 9 — PostgreSQL Database Verification (`backend-db-1`)
- **Steps**:
  ```powershell
  docker exec backend-db-1 psql -U disasterconnect -d disasterconnect `
    -c "SELECT id, name, email, role, is_approved, created_at FROM users ORDER BY created_at DESC LIMIT 5;" `
    -c "SELECT id, client_uuid, user_id, category, status, description, ST_Y(location::geometry) AS lat, ST_X(location::geometry) AS lng, created_at FROM reports ORDER BY created_at DESC LIMIT 5;"
  ```
- **Expected Outcome**:
  - The newly registered user row appears in `users` with matching `email`, `role`, and `is_approved = t` (for `citizen`).
  - The submitted report row appears in `reports` with `id` matching `Server ID`, `client_uuid` matching `Client UUID`, `category`, `status = submitted`, `description`, and PostGIS coordinates `lat = 24.8949`, `lng = 91.8687`.
