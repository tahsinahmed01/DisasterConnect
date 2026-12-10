# DisasterConnect — 5-Minute Live Presentation Demo Script

**Presenters**: Shakibul Alam Tanvir & Tahsin Ahmed (CSE-300 Project Lab)  
**Target Duration**: 5:00 minutes  

---

## Before Going on Stage (30-Second Prep Checklist)

1. Reset clean demo data (25 Sylhet reports across all categories/statuses, 15 facilities, 3 announcements):
   ```powershell
   cd backend
   docker compose up -d
   docker compose exec -T api npm run demo:reset
   ```
2. Verify API health & Swagger UI open cleanly in a browser tab: `http://localhost:3000/docs`.
3. Ensure Android Emulator / Samsung A52 has `adb reverse tcp:3000 tcp:3000` (if USB) and GPS fixed to Zindabazar, Sylhet (`24.8949, 91.8687`).
4. Keep **Citizen device/emulator** logged in as `citizen1@disasterconnect.dev` (`Citizen@123`) and have credentials handy for `admin@disasterconnect.dev` (`Admin@12345`) and `volunteer@disasterconnect.dev` (`Volunteer@123`).

---

## Minute-by-Minute Walkthrough

### 0:00 – 0:45 | Problem & Citizen Home (Online)
- **Show**: Citizen `HomeScreen`. Point out the emergency disclaimer (*"This app does not replace official emergency services."*), prominent **Report Emergency** CTA, latest published **Emergency Alert**, and nearest **3 Sylhet Facilities** calculated via PostGIS.
- **Tap**: **Nearby Facilities** -> show Map + List view -> tap a facility and tap **Directions** to demonstrate instant Google Maps turn-by-turn routing.
- **Narration**: *"Disasters cut internet connectivity first. DisasterConnect works offline-first using Room as the single source of truth."*

### 0:45 – 1:45 | Offline Citizen Report + True Offline Fallbacks
- **Action 1 (Disable Network)**: Enable Airplane Mode (or toggle Wi-Fi & mobile data off) on the Citizen device. Observe the persistent **Offline mode** banner across the top of the app.
- **Action 2 (Submit Report)**: Tap **Report Emergency** -> pick **Flood**, enter description (e.g., *"Bridge approach flooded near Zindabazar, 4 families stranded"*), keep auto-filled GPS or drag pin on the `osmdroid` map, attach a photo/video evidence clip (up to 10 MB photo / 100 MB video), and tap **Submit**.
- **Point out**:
  1. Report saves immediately to Room with a `PENDING` sync chip — zero crash, zero data loss.
  2. Immediate **Offline Emergency Fallback** prompt offers **Send Emergency SMS Now** (pre-filled GPS SMS via `ACTION_SENDTO`) and **Broadcast Nearby SOS** (Bluetooth/Wi-Fi Direct P2P broadcast to nearby responders).

### 1:45 – 2:30 | Reconnect -> Automatic Idempotent Sync
- **Action**: Turn Wi-Fi / Mobile Data back on.
- **Watch**: Without pressing anything, `NetworkMonitor` wakes WorkManager `SyncWorker`. Inside **My Reports**, watch the report badge transition automatically from `PENDING` -> `SYNCING` -> `SYNCED`, including uploading any attached media.
- **Narration**: *"Every report carries a client-generated UUID enforced as UNIQUE in PostgreSQL, so network drops or retries never create duplicates."*

### 2:30 – 3:30 | Admin Triage, Priority Override & Push Notification
- **Action**: Sign in as `admin@disasterconnect.dev` (`Admin@12345`) -> lands on **Admin Dashboard (`AdminReportsScreen`)**.
- **Show**: The newly synced Citizen report appears at the top with its computed priority score (`category + age + 500m cluster`).
- **Action**: Open/override priority (e.g., boost score to `98`) or advance status (`submitted -> under_review`). If FCM is configured on Play Store device/emulator, show the push notification delivered to the citizen/responder; otherwise point out Socket.IO real-time propagation and `/docs` Swagger endpoint.

### 3:30 – 4:30 | Volunteer Responder Filter, Atomic Accept & Status Timeline
- **Action**: Switch to `volunteer@disasterconnect.dev` (`Volunteer@123`) -> lands on **ResponderHomeScreen**.
- **Show**:
  1. Filter feed by category (`Flood`) or switch to **Responder Map** to inspect clustered incident pins.
  2. Mention **Offline Nearby SOS Radar** for receiving peer-to-peer SOS packets when cellular towers are down.
  3. Open the new Flood report -> tap **Accept Request** (`POST /reports/:id/accept`, atomic SQL update preventing two responders claiming the same incident — HTTP `409 Conflict` on race) -> update status to **In Progress** with note *"Inflatable rescue boat dispatched"* -> tap **Get Directions** to navigate directly to the victim's GPS coordinates.

### 4:30 – 5:00 | Admin Analytics & Wrap-Up
- **Action**: Switch back to **Admin** -> tap **Analytics (`AdminStatsScreen`)**.
- **Show**: Live metrics populated from the 25 seeded reports + demo incident: total reports by category bar chart, counts by status, 14-day trend, average response & resolution times computed from `report_status_history`, active approved volunteers, and Sylhet hotspot clusters.
- **Open Profile -> About DisasterConnect**: Show team attribution and wrap up.
