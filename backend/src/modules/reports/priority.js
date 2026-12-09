const db = require('../../db/pool');
const logger = require('../../config/logger');

const CATEGORY_WEIGHTS = {
  medical: 50,
  fire: 50,
  flood: 35,
  missing_person: 30,
  road_blockage: 20,
  other: 10,
};

const CLUSTER_RADIUS_METERS = 500;
const DEFAULT_RECOMPUTE_INTERVAL_MS = 5 * 60 * 1000;

/**
 * Pure priority formula (0..100):
 * - Base weight by category (medical/fire highest -> flood -> missing_person -> road_blockage -> other)
 * - Age bonus: +1 point per 15 open minutes (capped at +25)
 * - Nearby cluster bonus: +5 points per open same-category report within 500m (capped at +25)
 */
function calculatePriorityScore({ category, ageMinutes = 0, nearbyCount = 0 }) {
  const base = CATEGORY_WEIGHTS[category] ?? CATEGORY_WEIGHTS.other;
  const safeAge = Number.isFinite(ageMinutes) ? Math.max(0, ageMinutes) : 0;
  const safeNearby = Number.isFinite(nearbyCount) ? Math.max(0, nearbyCount) : 0;

  const ageBonus = Math.min(25, Math.floor(safeAge / 15));
  const clusterBonus = Math.min(25, Math.floor(safeNearby) * 5);

  return Math.min(100, Math.max(0, base + ageBonus + clusterBonus));
}

async function countNearbyOpenSimilarReports(client, { category, lat, lng, excludeReportId = null }) {
  const params = [category, lng, lat, CLUSTER_RADIUS_METERS];
  let excludeClause = '';
  if (excludeReportId) {
    params.push(excludeReportId);
    excludeClause = `AND id <> $${params.length}`;
  }

  const { rows } = await client.query(
    `SELECT COUNT(*)::int AS nearby_count
     FROM reports
     WHERE category = $1
       AND status NOT IN ('resolved', 'rejected')
       ${excludeClause}
       AND ST_DWithin(
         location,
         ST_SetSRID(ST_MakePoint($2, $3), 4326)::geography,
         $4
       )`,
    params,
  );
  return rows[0]?.nearby_count || 0;
}

async function computePriorityForReport(
  client,
  { category, lat, lng, createdAt = new Date(), excludeReportId = null },
) {
  const nearbyCount = await countNearbyOpenSimilarReports(client, {
    category,
    lat,
    lng,
    excludeReportId,
  });
  const ageMinutes = Math.max(0, (Date.now() - new Date(createdAt).getTime()) / 60000);
  return calculatePriorityScore({ category, ageMinutes, nearbyCount });
}

async function recomputeOpenReportPriorities() {
  const { rows } = await db.query(
    `SELECT id, category,
            ST_Y(location::geometry) AS lat,
            ST_X(location::geometry) AS lng,
            created_at,
            priority_score
     FROM reports
     WHERE status NOT IN ('resolved', 'rejected')
       AND priority_overridden = FALSE`,
  );

  let updated = 0;
  for (const row of rows) {
    const nextScore = await computePriorityForReport(db, {
      category: row.category,
      lat: row.lat,
      lng: row.lng,
      createdAt: row.created_at,
      excludeReportId: row.id,
    });
    if (nextScore !== row.priority_score) {
      await db.query('UPDATE reports SET priority_score = $2 WHERE id = $1 AND priority_overridden = FALSE', [
        row.id,
        nextScore,
      ]);
      updated++;
    }
  }
  return { checked: rows.length, updated };
}

function startPriorityScheduler(intervalMs = DEFAULT_RECOMPUTE_INTERVAL_MS) {
  const timer = setInterval(async () => {
    try {
      const summary = await recomputeOpenReportPriorities();
      if (summary.updated > 0) {
        logger.info(`Priority engine recomputed ${summary.updated}/${summary.checked} open report(s).`);
      }
    } catch (err) {
      logger.warn(`Priority scheduler tick failed: ${err.message}`);
    }
  }, intervalMs);

  timer.unref();
  return () => clearInterval(timer);
}

module.exports = {
  CATEGORY_WEIGHTS,
  CLUSTER_RADIUS_METERS,
  calculatePriorityScore,
  computePriorityForReport,
  recomputeOpenReportPriorities,
  startPriorityScheduler,
};
