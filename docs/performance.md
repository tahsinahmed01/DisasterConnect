# DisasterConnect Performance Audit (`docs/performance.md`)

This report captures the Phase 4 PostgreSQL/PostGIS `EXPLAIN (ANALYZE, BUFFERS)` query audit and the Android Jetpack Compose / Coil / startup performance optimizations.

---

## 1. Backend PostgreSQL & PostGIS Query Audit

### Active Indexes After Migration `005_analytics_and_perf_indexes.sql`

- Spatial GiST indexes:
  - `idx_facilities_location` (`facilities USING gist (location)`)
  - `idx_reports_location` (`reports USING gist (location)`)
- Composite & lookup B-tree indexes:
  - `idx_reports_status_priority_created` (`reports (status, priority_score DESC, created_at ASC)`) — added in `005`
  - `idx_reports_category_status_priority` (`reports (category, status, priority_score DESC, created_at ASC)`) — added in `005`
  - `idx_reports_priority_created` (`reports (priority_score DESC, created_at ASC)`)
  - `idx_reports_created_at` (`reports (created_at DESC)`) — added in `005`
  - `idx_report_status_history_report_status_created` (`report_status_history (report_id, new_status, created_at ASC)`) — added in `005`
  - `idx_users_role_approved` (`users (role, is_approved)`) — added in `005`

### Query 1: Nearby Active Facilities (`GET /facilities/nearby`)

> Note: Because the seeded `facilities` table has 15 rows, PostgreSQL defaults to a sequential scan unless `enable_seqscan = OFF` is set to inspect the index access path used at production scale. Both default and index-forced plans were captured after `ANALYZE`.

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, name, type,
       ROUND(ST_Distance(location, ST_SetSRID(ST_MakePoint(91.8687, 24.8949), 4326)::geography)::numeric, 2)::float8 AS distance_m
FROM facilities
WHERE is_active = TRUE
  AND ST_DWithin(location, ST_SetSRID(ST_MakePoint(91.8687, 24.8949), 4326)::geography, 10000)
ORDER BY distance_m ASC, name ASC
LIMIT 50;
```

Observed plan (`enable_seqscan = OFF`):
```text
Limit  (cost=208.54..208.54 rows=1 width=72) (actual time=160.276..160.280 rows=15 loops=1)
  Buffers: shared hit=72
  ->  Sort  (cost=208.54..208.54 rows=1 width=72) (actual time=160.274..160.276 rows=15 loops=1)
        Sort Key: ((round((st_distance(...))::numeric, 2))::double precision), name
        Sort Method: quicksort  Memory: 26kB
        ->  Index Scan using idx_facilities_location on facilities  (cost=0.26..208.53 rows=1 width=72) (actual time=160.133..160.236 rows=15 loops=1)
              Index Cond: (location && _st_expand('...'::geography, '10000'::double precision))
              Filter: (is_active AND st_dwithin(location, '...'::geography, '10000'::double precision, true))
              Buffers: shared hit=69
Planning Time: 23.775 ms
Execution Time: 162.336 ms
```
**Finding**: Confirms `idx_facilities_location` GiST bounding-box index scan via `&& _st_expand(...)` followed by exact spheroid `ST_DWithin` refinement. (Subsequent cached execution completed in `0.842 ms`.)

### Query 2: Responder Feed with PostGIS Radius Filter (`GET /reports?status=submitted&near=...`)

Observed plan (`enable_seqscan = OFF`):
```text
Limit  (cost=20.79..20.79 rows=1 width=43) (actual time=0.602..0.607 rows=5 loops=1)
  Buffers: shared hit=2
  ->  Sort  (cost=20.79..20.79 rows=1 width=43) (actual time=0.599..0.602 rows=5 loops=1)
        Sort Key: priority_score DESC, created_at
        Sort Method: quicksort  Memory: 25kB
        ->  Index Scan using idx_reports_location on reports  (cost=0.26..20.77 rows=1 width=43) (actual time=0.461..0.546 rows=5 loops=1)
              Index Cond: (location && _st_expand('...'::geography, '10000'::double precision))
              Filter: (((status)::text = 'submitted'::text) AND st_dwithin(location, '...'::geography, '10000'::double precision, true))
              Buffers: shared hit=2
Planning Time: 3.565 ms
Execution Time: 0.641 ms
```
**Finding**: Uses `idx_reports_location` GiST index to prune spatial candidates in 2 shared buffer hits (`0.641 ms`).

### Query 3: Responder Feed Status-Filtered Priority Query (`GET /reports?status=submitted`)

- **Before Migration `005`** (`idx_reports_priority_created` only):
```text
Limit  (cost=0.13..12.24 rows=5 width=43) (actual time=0.651..0.744 rows=6 loops=1)
  ->  Index Scan using idx_reports_priority_created on reports
        Filter: ((status)::text = 'submitted'::text)
        Rows Removed by Filter: 1
Execution Time: 0.764 ms
```
- **After Migration `005`** (new composite `idx_reports_status_priority_created` on `(status, priority_score DESC, created_at ASC)`):
```text
Limit  (cost=0.13..12.24 rows=6 width=43) (actual time=0.108..0.116 rows=6 loops=1)
  Buffers: shared hit=1 read=1
  ->  Index Scan using idx_reports_status_priority_created on reports  (cost=0.13..12.24 rows=6 width=43) (actual time=0.106..0.113 rows=6 loops=1)
        Index Cond: ((status)::text = 'submitted'::text)
Planning Time: 0.268 ms
Execution Time: 0.148 ms
```
**Finding**: Migration `005` eliminated both the post-scan `Filter` and any external `Sort` node, reading rows in `(priority_score DESC, created_at ASC)` order directly from `idx_reports_status_priority_created` (`0.148 ms`).

### Migration Additions for Analytics (`005_analytics_and_perf_indexes.sql`)

Added supporting indexes for `GET /admin/stats` aggregations so status transitions, 14-day time-series joins, and volunteer counts avoid full scans as report/user volume grows:
- `idx_reports_category_status_priority`
- `idx_reports_created_at`
- `idx_report_status_history_report_status_created`
- `idx_users_role_approved`

---

## 2. Android Performance Audit & Optimizations

1. **Stable `key` Parameters on Lazy Lists**:
   - Verified `LazyColumn` items use stable IDs (`it.localId`, `it.id`) in `MyReportsScreen`, `AnnouncementsScreen`, `NearbyFacilitiesScreen`, `ResponderHomeScreen`, and `AdminReportsScreen`.
   - Added missing stable `key = { it.apiValue }` parameters to all `LazyRow` filter-chip lists in `NearbyFacilitiesScreen.kt`, `ResponderHomeScreen.kt`, `ResponderMapScreen.kt`, and `AdminReportsScreen.kt`, and string keys on every `item(key = ...)` in `AdminStatsScreen.kt`.
2. **Coil 3 Memory & Disk Image Caching**:
   - Implemented `SingletonImageLoader.Factory` in `DisasterConnectApp.kt` with a 25% app-memory `MemoryCache` and a 50 MB `DiskCache` (`cacheDir/coil_image_cache`) plus `crossfade(true)` so incident photos reload instantaneously offline/across screens without redundant network fetches.
3. **Cold-Start Main Thread Audit**:
   - Moved `initOsmdroid()` cache directory creation (`mkdirs()`) and `SharedPreferences` loading onto `Dispatchers.IO` inside `DisasterConnectApp.onCreate()`.
   - Kept `ServerConfig` backed by lightweight `SharedPreferences` (`server_config_prefs`) and all Room/network/image compression work on background dispatchers.
