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
  const [summaryRes, statusRes, categoryRes, usersRes, facilitiesRes, announcementsRes] = await Promise.all([
    db.query(
      `SELECT COUNT(*)::int AS total_reports,
              COUNT(*) FILTER (WHERE is_flagged = TRUE)::int AS flagged_reports
       FROM reports`,
    ),
    db.query('SELECT status, COUNT(*)::int AS count FROM reports GROUP BY status'),
    db.query('SELECT category, COUNT(*)::int AS count FROM reports GROUP BY category'),
    db.query(
      `SELECT COUNT(*)::int AS total_users,
              COUNT(*) FILTER (WHERE role = 'volunteer' AND is_approved = FALSE)::int AS pending_volunteers
       FROM users`,
    ),
    db.query('SELECT COUNT(*)::int AS active_facilities FROM facilities WHERE is_active = TRUE'),
    db.query('SELECT COUNT(*)::int AS published_announcements FROM announcements WHERE is_published = TRUE'),
  ]);

  const reportsByStatus = {};
  for (const row of statusRes.rows) reportsByStatus[row.status] = row.count;

  const reportsByCategory = {};
  for (const row of categoryRes.rows) reportsByCategory[row.category] = row.count;

  return {
    total_reports: summaryRes.rows[0].total_reports,
    flagged_reports: summaryRes.rows[0].flagged_reports,
    pending_volunteers: usersRes.rows[0].pending_volunteers,
    total_users: usersRes.rows[0].total_users,
    active_facilities: facilitiesRes.rows[0].active_facilities,
    published_announcements: announcementsRes.rows[0].published_announcements,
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
