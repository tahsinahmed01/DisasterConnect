# Offline Sync Verification Plan (`docs/offline-test.md`)

This checklist verifies DisasterConnect's offline-first architecture, `NetworkMonitor` + persistent `OfflineBanner`, `POST /sync/reports` idempotent batch endpoint, and `SyncWorker` (`WorkManager` + `HiltWorker`).

## Prerequisites

1. Docker Desktop is running and the backend stack is up:
   ```powershell
   cd backend
   docker compose up -d --build
   docker compose exec api npm run migrate
   docker compose exec api npm run seed
   ```
2. Android debug APK is installed on an emulator (`emulator-5554`) and you are logged in as `citizen1@disasterconnect.dev` (`Citizen@123`).
3. Optional mock Sylhet GPS:
   ```powershell
   adb -s emulator-5554 emu geo fix 91.8687 24.8949
   ```

---

## Test 1: Persistent Offline Banner & 3 Offline Reports -> Reconnect

### Steps
1. Enable Airplane Mode on the emulator (via Quick Settings or `adb`):
   ```powershell
   adb -s emulator-5554 shell cmd connectivity airplane-mode enable
   ```
2. Verify the dark **`Offline mode — reports are saved locally and will sync automatically.`** banner appears at the top of `HomeScreen`, `CreateReportScreen`, and `MyReportsScreen`.
3. Submit **3 distinct emergency reports** (e.g., `Flood`, `Fire`, `Medical`, each with a description >= 10 characters).
4. Open **My Reports** while still offline.
   - **Expected**: All 3 reports appear immediately from Room with the **`PENDING`** sync chip (`0` data loss, no crashes).
5. Disable Airplane Mode:
   ```powershell
   adb -s emulator-5554 shell cmd connectivity airplane-mode disable
   ```
6. Wait 5–10 seconds without pressing any button.
   - **Expected**:
     - The persistent `OfflineBanner` disappears automatically.
     - `NetworkMonitor` triggers `SyncWorker` automatically, transitioning items `PENDING -> SYNCING -> SYNCED`.
     - Verify in PostgreSQL that all 3 reports exist **exactly once** (one row per `client_uuid`):
       ```powershell
       docker exec backend-db-1 psql -U disasterconnect -d disasterconnect -c "SELECT id, client_uuid, category, status, created_at FROM reports ORDER BY created_at DESC LIMIT 5;"
       ```

---

## Test 2: Kill App Mid-Sync / While Offline -> Zero Loss, Zero Duplicates

### Steps
1. Enable Airplane Mode:
   ```powershell
   adb -s emulator-5554 shell cmd connectivity airplane-mode enable
   ```
2. Create 2 reports in `CreateReportScreen` and verify both show `PENDING` in **My Reports**.
3. Force-stop (kill) the app process:
   ```powershell
   adb -s emulator-5554 shell am force-stop com.disasterconnect
   ```
4. Re-enable connectivity and relaunch the app:
   ```powershell
   adb -s emulator-5554 shell cmd connectivity airplane-mode disable
   adb -s emulator-5554 shell am start -n com.disasterconnect/.MainActivity
   ```
5. Open **My Reports** and wait a few seconds.
   - **Expected**:
     - `DisasterConnectApp` + `StartupViewModel` enqueue `SyncWorker` on app start.
     - Both reports transition to `SYNCED` with server IDs.
     - Even if `SyncWorker` retries an already-uploaded `client_uuid`, `POST /sync/reports` returns `{ status: "already_exists", server_id }` and PostgreSQL contains **zero duplicate rows**.

---

## Test 3: Manual Retry on `FAILED` Items

### Steps
1. Stop only the backend API container while keeping Wi-Fi enabled on the emulator (`docker compose stop api`), or submit a report that fails 5 consecutive `SyncWorker` retry attempts.
2. Once `retryCount >= 5` (or a server `invalid` response is returned), observe the report card in **My Reports**:
   - **Expected**: Sync badge displays **`FAILED`**, the error reason is shown, and a manual **`Retry`** button appears on the card.
3. Restart the backend (`docker compose start api`) and tap **`Retry`** on the failed card.
   - **Expected**: `retryCount` resets to `0`, report transitions `PENDING -> SYNCING -> SYNCED`, and the **`Retry`** button disappears.

---

## Automated Backend Verification

Run the Jest + Supertest integration suite:
```powershell
cd backend
npm test
```
Expected: All tests in `backend/tests/integration/sync.test.js` pass (401 unauthenticated check, idempotent double-batch zero-duplicate check, and mixed valid/already_exists/nearby-duplicate/invalid batch check).
