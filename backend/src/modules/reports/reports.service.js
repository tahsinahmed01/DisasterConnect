const db = require('../../db/pool');
const AppError = require('../../utils/AppError');
const { MAX_FILES } = require('../../middleware/upload.middleware');

// Report columns as exposed by the API, with images aggregated as JSON.
const REPORT_SELECT = `
  SELECT r.id, r.client_uuid, r.user_id, r.category, r.description,
         ST_Y(r.location::geometry) AS lat, ST_X(r.location::geometry) AS lng,
         r.priority_score, r.status, r.is_flagged, r.assigned_volunteer_id,
         r.created_at, r.updated_at,
         COALESCE((
           SELECT json_agg(json_build_object('id', i.id, 'url', '/uploads/' || i.file_path, 'created_at', i.created_at)
                           ORDER BY i.created_at, i.id)
           FROM report_images i WHERE i.report_id = r.id
         ), '[]'::json) AS images
  FROM reports r`;

async function findById(id) {
  const { rows } = await db.query(`${REPORT_SELECT} WHERE r.id = $1`, [id]);
  return rows[0] || null;
}

/**
 * Idempotent create keyed by client_uuid.
 * Returns { report, created } — created=false when the caller already submitted this client_uuid.
 */
async function createReport(user, { client_uuid: clientUuid, category, description, lat, lng }) {
  const { id, created } = await db.withTransaction(async (client) => {
    const inserted = await client.query(
      `INSERT INTO reports (client_uuid, user_id, category, description, location)
       VALUES ($1, $2, $3, $4, ST_SetSRID(ST_MakePoint($5, $6), 4326)::geography)
       ON CONFLICT (client_uuid) DO NOTHING
       RETURNING id, status`,
      [clientUuid, user.id, category, description, lng, lat],
    );

    if (inserted.rows[0]) {
      const report = inserted.rows[0];
      await client.query(
        `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
         VALUES ($1, $2, NULL, $3, 'Report submitted')`,
        [report.id, user.id, report.status],
      );
      return { id: report.id, created: true };
    }

    const existing = await client.query('SELECT id, user_id FROM reports WHERE client_uuid = $1', [clientUuid]);
    if (existing.rows[0].user_id !== user.id) {
      throw AppError.conflict('client_uuid is already used by another report', 'CLIENT_UUID_CONFLICT');
    }
    return { id: existing.rows[0].id, created: false };
  });

  return { report: await findById(id), created };
}

async function listPage(whereSql, params, { limit, offset }) {
  const [page, count] = await Promise.all([
    db.query(
      `${REPORT_SELECT} WHERE ${whereSql} ORDER BY r.created_at DESC, r.id
       LIMIT $${params.length + 1} OFFSET $${params.length + 2}`,
      [...params, limit, offset],
    ),
    db.query(`SELECT COUNT(*)::int AS total FROM reports r WHERE ${whereSql}`, params),
  ]);
  return { data: page.rows, meta: { limit, offset, total: count.rows[0].total } };
}

function listMine(user, pagination) {
  return listPage('r.user_id = $1', [user.id], pagination);
}

/** Admins see every assigned report; volunteers see only their own assignments. */
function listAssigned(user, pagination) {
  if (user.role === 'admin') return listPage('r.assigned_volunteer_id IS NOT NULL', [], pagination);
  return listPage('r.assigned_volunteer_id = $1', [user.id], pagination);
}

/** Loads a report and enforces: owner, assigned (approved) volunteer, or admin. */
async function getAuthorizedReport(user, id) {
  const report = await findById(id);
  if (!report) throw AppError.notFound('Report not found');

  const isOwner = report.user_id === user.id;
  const isAdmin = user.role === 'admin';
  const isAssigned = user.role === 'volunteer' && report.assigned_volunteer_id === user.id;

  if (isOwner || isAdmin) return report;
  if (isAssigned) {
    if (!user.is_approved) {
      throw AppError.forbidden('Volunteer account is pending admin approval', 'VOLUNTEER_NOT_APPROVED');
    }
    return report;
  }
  throw AppError.forbidden('You are not allowed to view this report');
}

async function getReportDetail(user, id) {
  const report = await getAuthorizedReport(user, id);
  const { rows } = await db.query(
    `SELECT id, changed_by, old_status, new_status, note, created_at
     FROM report_status_history WHERE report_id = $1 ORDER BY created_at, id`,
    [id],
  );
  return { ...report, status_history: rows };
}

/** Only the owner or an admin may attach images. Runs before multer so nothing is written otherwise. */
async function assertCanUploadImages(user, id) {
  const { rows } = await db.query('SELECT user_id FROM reports WHERE id = $1', [id]);
  if (!rows[0]) throw AppError.notFound('Report not found');
  if (rows[0].user_id !== user.id && user.role !== 'admin') {
    throw AppError.forbidden('Only the report owner or an admin can upload images');
  }
}

async function addImages(reportId, fileNames) {
  return db.withTransaction(async (client) => {
    // Lock the report row so concurrent uploads can't exceed the per-report limit.
    await client.query('SELECT id FROM reports WHERE id = $1 FOR UPDATE', [reportId]);
    const { rows } = await client.query('SELECT COUNT(*)::int AS n FROM report_images WHERE report_id = $1', [reportId]);
    if (rows[0].n + fileNames.length > MAX_FILES) {
      throw AppError.badRequest(
        `A report can have at most ${MAX_FILES} images (currently ${rows[0].n})`,
        'TOO_MANY_FILES',
      );
    }
    const inserted = await client.query(
      `INSERT INTO report_images (report_id, file_path)
       SELECT $1, unnest($2::text[])
       RETURNING id, '/uploads/' || file_path AS url, created_at`,
      [reportId, fileNames],
    );
    return inserted.rows;
  });
}

module.exports = {
  findById,
  createReport,
  listMine,
  listAssigned,
  getReportDetail,
  assertCanUploadImages,
  addImages,
};
