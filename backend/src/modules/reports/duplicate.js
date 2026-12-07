/**
 * Duplicate Detection v1:
 * Checks whether another report with the same category already exists within
 * 100 meters and 30 minutes of the newly created report.
 */
async function findProbableDuplicate(client, { category, lat, lng, excludeReportId }) {
  const { rows } = await client.query(
    `SELECT id
     FROM reports
     WHERE category = $1
       AND id <> $2
       AND created_at >= NOW() - INTERVAL '30 minutes'
       AND ST_DWithin(location, ST_SetSRID(ST_MakePoint($3, $4), 4326)::geography, 100)
     ORDER BY created_at DESC
     LIMIT 1`,
    [category, excludeReportId, lng, lat],
  );
  return rows[0] || null;
}

module.exports = { findProbableDuplicate };
