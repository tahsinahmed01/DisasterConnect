const db = require('../../db/pool');
const AppError = require('../../utils/AppError');
const { USER_COLUMNS } = require('../auth/auth.service');
const reportsService = require('../reports/reports.service');

async function listUsers({ role, is_approved: isApproved, limit, offset }) {
  const conditions = [];
  const params = [];

  if (role) {
    params.push(role);
    conditions.push(`role = $${params.length}`);
  }
  if (isApproved !== undefined) {
    params.push(isApproved);
    conditions.push(`is_approved = $${params.length}`);
  }

  const whereSql = conditions.length ? `WHERE ${conditions.join(' AND ')}` : '';

  const [page, count] = await Promise.all([
    db.query(
      `SELECT ${USER_COLUMNS} FROM users ${whereSql}
       ORDER BY created_at DESC, id ASC
       LIMIT $${params.length + 1} OFFSET $${params.length + 2}`,
      [...params, limit, offset],
    ),
    db.query(`SELECT COUNT(*)::int AS total FROM users ${whereSql}`, params),
  ]);

  return { data: page.rows, meta: { limit, offset, total: count.rows[0].total } };
}

async function updateUser(id, { is_approved: isApproved, role }) {
  const { rows } = await db.query(
    `UPDATE users
     SET is_approved = COALESCE($2::boolean, is_approved),
         role        = COALESCE($3::varchar, role)
     WHERE id = $1
     RETURNING ${USER_COLUMNS}`,
    [id, isApproved ?? null, role ?? null],
  );
  if (!rows[0]) throw AppError.notFound('User not found');
  return rows[0];
}

async function flagReport(adminUser, reportId, { is_flagged: isFlagged, note }) {
  await db.withTransaction(async (client) => {
    const { rows } = await client.query(
      'SELECT id, status FROM reports WHERE id = $1 FOR UPDATE',
      [reportId],
    );
    if (!rows[0]) throw AppError.notFound('Report not found');

    await client.query('UPDATE reports SET is_flagged = $2 WHERE id = $1', [reportId, isFlagged]);
    const historyNote = note ?? (isFlagged ? 'Flagged by admin' : 'Flag cleared by admin');
    await client.query(
      `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
       VALUES ($1, $2, $3, $3, $4)`,
      [reportId, adminUser.id, rows[0].status, historyNote],
    );
  });

  return reportsService.getReportDetail(adminUser, reportId);
}

async function updateReportPriority(adminUser, reportId, { priority_score: priorityScore, note }) {
  await db.withTransaction(async (client) => {
    const { rows } = await client.query(
      'SELECT id, status FROM reports WHERE id = $1 FOR UPDATE',
      [reportId],
    );
    if (!rows[0]) throw AppError.notFound('Report not found');

    await client.query(
      'UPDATE reports SET priority_score = $2, priority_overridden = TRUE WHERE id = $1',
      [reportId, priorityScore],
    );
    await client.query(
      `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
       VALUES ($1, $2, $3, $3, $4)`,
      [reportId, adminUser.id, rows[0].status, note ?? `Priority set to ${priorityScore}`],
    );
  });

  return reportsService.getReportDetail(adminUser, reportId);
}

async function getStats() {
  const [
    summaryRes,
    statusRes,
    categoryRes,
    dailyRes,
    timingRes,
    areasRes,
    usersRes,
    facilitiesRes,
    announcementsRes,
  ] = await Promise.all([
    db.query(
      `SELECT COUNT(*)::int AS total_reports,
              COUNT(*) FILTER (WHERE is_flagged = TRUE)::int AS flagged_reports
       FROM reports`,
    ),
    db.query('SELECT status, COUNT(*)::int AS count FROM reports GROUP BY status'),
    db.query('SELECT category, COUNT(*)::int AS count FROM reports GROUP BY category'),
    db.query(
      `WITH days AS (
         SELECT generate_series(
           (NOW() AT TIME ZONE 'UTC')::date - INTERVAL '13 days',
           (NOW() AT TIME ZONE 'UTC')::date,
           INTERVAL '1 day'
         )::date AS day
       )
       SELECT to_char(d.day, 'YYYY-MM-DD') AS date,
              COUNT(r.id)::int AS count
       FROM days d
       LEFT JOIN reports r
         ON (r.created_at AT TIME ZONE 'UTC')::date = d.day
       GROUP BY d.day
       ORDER BY d.day ASC`,
    ),
    db.query(
      `WITH transitions AS (
         SELECT
           r.id AS report_id,
           COALESCE(MIN(h.created_at) FILTER (WHERE h.new_status = 'submitted'), r.created_at) AS submitted_at,
           MIN(h.created_at) FILTER (WHERE h.new_status = 'assigned') AS assigned_at,
           MIN(h.created_at) FILTER (WHERE h.new_status = 'resolved') AS resolved_at
         FROM reports r
         LEFT JOIN report_status_history h ON h.report_id = r.id
         GROUP BY r.id, r.created_at
       )
       SELECT
         ROUND(AVG(EXTRACT(EPOCH FROM (assigned_at - submitted_at)) / 60.0)
           FILTER (WHERE assigned_at IS NOT NULL AND assigned_at >= submitted_at)::numeric, 2)::float8 AS avg_response_minutes,
         ROUND(AVG(EXTRACT(EPOCH FROM (resolved_at - assigned_at)) / 60.0)
           FILTER (WHERE assigned_at IS NOT NULL AND resolved_at IS NOT NULL AND resolved_at >= assigned_at)::numeric, 2)::float8 AS avg_resolution_minutes
       FROM transitions`,
    ),
    db.query(
      `SELECT ROUND(ST_Y(location::geometry)::numeric, 2)::float8 AS lat,
              ROUND(ST_X(location::geometry)::numeric, 2)::float8 AS lng,
              COUNT(*)::int AS count
       FROM reports
       GROUP BY 1, 2
       ORDER BY count DESC, lat ASC, lng ASC
       LIMIT 5`,
    ),
    db.query(
      `SELECT COUNT(*)::int AS total_users,
              COUNT(*) FILTER (WHERE role = 'volunteer' AND is_approved = FALSE)::int AS pending_volunteers,
              COUNT(*) FILTER (WHERE role = 'volunteer' AND is_approved = TRUE)::int AS active_approved_volunteers
       FROM users`,
    ),
    db.query('SELECT COUNT(*)::int AS active_facilities FROM facilities WHERE is_active = TRUE'),
    db.query('SELECT COUNT(*)::int AS published_announcements FROM announcements WHERE is_published = TRUE'),
  ]);

  const reportsByStatus = {};
  for (const row of statusRes.rows) reportsByStatus[row.status] = row.count;

  const reportsByCategory = {};
  for (const row of categoryRes.rows) reportsByCategory[row.category] = row.count;

  const timingRow = timingRes.rows[0] || {};

  return {
    total_reports: summaryRes.rows[0].total_reports,
    flagged_reports: summaryRes.rows[0].flagged_reports,
    pending_volunteers: usersRes.rows[0].pending_volunteers,
    active_approved_volunteers: usersRes.rows[0].active_approved_volunteers,
    total_users: usersRes.rows[0].total_users,
    active_facilities: facilitiesRes.rows[0].active_facilities,
    published_announcements: announcementsRes.rows[0].published_announcements,
    avg_response_minutes: timingRow.avg_response_minutes ?? null,
    avg_resolution_minutes: timingRow.avg_resolution_minutes ?? null,
    reports_per_day: dailyRes.rows,
    top_affected_areas: areasRes.rows,
    reports_by_status: reportsByStatus,
    reports_by_category: reportsByCategory,
  };
}

module.exports = {
  listUsers,
  updateUser,
  flagReport,
  updateReportPriority,
  getStats,
};
