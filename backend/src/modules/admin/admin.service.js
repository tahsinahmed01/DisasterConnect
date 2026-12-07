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

    await client.query('UPDATE reports SET priority_score = $2 WHERE id = $1', [reportId, priorityScore]);
    await client.query(
      `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
       VALUES ($1, $2, $3, $3, $4)`,
      [reportId, adminUser.id, rows[0].status, note ?? `Priority set to ${priorityScore}`],
    );
  });

  return reportsService.getReportDetail(adminUser, reportId);
}

module.exports = {
  listUsers,
  updateUser,
  flagReport,
  updateReportPriority,
};
