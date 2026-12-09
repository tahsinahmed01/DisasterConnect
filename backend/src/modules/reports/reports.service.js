const db = require('../../db/pool');
const AppError = require('../../utils/AppError');
const { MAX_FILES } = require('../../middleware/upload.middleware');
const { findProbableDuplicate } = require('./duplicate');
const { computePriorityForReport } = require('./priority');
const notificationService = require('../../services/notification.service');
const socketService = require('../../services/socket.service');

// Validated status workflow transitions:
// submitted -> under_review -> assigned -> in_progress -> resolved
// flagged -> under_review | rejected
// Admins may also transition any non-terminal status to 'rejected' or 'flagged'.
const BASE_TRANSITIONS = {
  submitted: ['under_review'],
  under_review: ['assigned'],
  assigned: ['in_progress'],
  in_progress: ['resolved'],
  flagged: ['under_review', 'rejected'],
  resolved: [],
  rejected: [],
};

const TERMINAL_STATUSES = new Set(['resolved', 'rejected']);
const ADMIN_ONLY_TARGET_STATUSES = new Set(['under_review', 'assigned', 'rejected', 'flagged']);

// Report columns as exposed by the API, with images aggregated as JSON.
const REPORT_SELECT = `
  SELECT r.id, r.client_uuid, r.user_id, r.category, r.description,
         ST_Y(r.location::geometry) AS lat, ST_X(r.location::geometry) AS lng,
         r.priority_score, r.status, r.is_flagged, r.assigned_volunteer_id,
         r.created_at, r.updated_at,
         COALESCE((
           SELECT json_agg(
             json_build_object(
               'id', i.id,
               'url', '/uploads/' || i.file_path,
               'media_type', i.media_type,
               'created_at', i.created_at
             )
             ORDER BY i.created_at, i.id
           )
           FROM report_images i WHERE i.report_id = r.id
         ), '[]'::json) AS images,
         COALESCE((
           SELECT json_agg(
             json_build_object(
               'url', '/uploads/' || i.file_path,
               'media_type', i.media_type
             )
             ORDER BY i.created_at, i.id
           )
           FROM report_images i WHERE i.report_id = r.id
         ), '[]'::json) AS media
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
    const initialPriority = await computePriorityForReport(client, { category, lat, lng });
    const inserted = await client.query(
      `INSERT INTO reports (client_uuid, user_id, category, description, location, priority_score)
       VALUES ($1, $2, $3, $4, ST_SetSRID(ST_MakePoint($5, $6), 4326)::geography, $7)
       ON CONFLICT (client_uuid) DO NOTHING
       RETURNING id, status`,
      [clientUuid, user.id, category, description, lng, lat, initialPriority],
    );

    if (inserted.rows[0]) {
      const report = inserted.rows[0];
      await client.query(
        `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
         VALUES ($1, $2, NULL, $3, 'Report submitted')`,
        [report.id, user.id, report.status],
      );

      const duplicate = await findProbableDuplicate(client, {
        category,
        lat,
        lng,
        excludeReportId: report.id,
      });

      if (duplicate) {
        await client.query('UPDATE reports SET is_flagged = TRUE WHERE id = $1', [report.id]);
        await client.query(
          `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
           VALUES ($1, NULL, $2, $2, 'Probable duplicate')`,
          [report.id, report.status],
        );
      }

      return { id: report.id, created: true };
    }

    const existing = await client.query('SELECT id, user_id FROM reports WHERE client_uuid = $1', [clientUuid]);
    if (existing.rows[0].user_id !== user.id) {
      throw AppError.conflict('client_uuid is already used by another report', 'CLIENT_UUID_CONFLICT');
    }
    return { id: existing.rows[0].id, created: false };
  });

  const report = await findById(id);
  if (created && report) {
    socketService.emitReportCreated(report);
    void notificationService.notifyNewReportToVolunteers(report);
  }
  return { report, created };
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

/** Responder feed with dynamic filters + PostGIS radius + priority_score DESC, created_at ASC sort. */
async function listResponderFeed({
  category,
  status,
  priority_min: priorityMin,
  priority_max: priorityMax,
  near,
  page,
  limit,
}) {
  const conditions = [];
  const params = [];

  if (category) {
    params.push(category);
    conditions.push(`r.category = $${params.length}`);
  }
  if (status) {
    params.push(status);
    conditions.push(`r.status = $${params.length}`);
  }
  if (priorityMin !== undefined) {
    params.push(priorityMin);
    conditions.push(`r.priority_score >= $${params.length}`);
  }
  if (priorityMax !== undefined) {
    params.push(priorityMax);
    conditions.push(`r.priority_score <= $${params.length}`);
  }
  if (near) {
    params.push(near.lng, near.lat, near.radiusKm * 1000);
    const lngIdx = params.length - 2;
    const latIdx = params.length - 1;
    const radIdx = params.length;
    conditions.push(
      `ST_DWithin(r.location, ST_SetSRID(ST_MakePoint($${lngIdx}, $${latIdx}), 4326)::geography, $${radIdx})`,
    );
  }

  const whereSql = conditions.length ? `WHERE ${conditions.join(' AND ')}` : '';
  const offset = (page - 1) * limit;

  const [rowsRes, countRes] = await Promise.all([
    db.query(
      `${REPORT_SELECT} ${whereSql}
       ORDER BY r.priority_score DESC, r.created_at ASC, r.id ASC
       LIMIT $${params.length + 1} OFFSET $${params.length + 2}`,
      [...params, limit, offset],
    ),
    db.query(`SELECT COUNT(*)::int AS total FROM reports r ${whereSql}`, params),
  ]);

  return {
    data: rowsRes.rows,
    meta: {
      page,
      limit,
      offset,
      total: countRes.rows[0].total,
    },
  };
}

/** Loads a report and enforces: owner, admin, or approved volunteer. */
async function getAuthorizedReport(user, id) {
  const report = await findById(id);
  if (!report) throw AppError.notFound('Report not found');

  if (report.user_id === user.id || user.role === 'admin') {
    return report;
  }
  if (user.role === 'volunteer') {
    if (!user.is_approved) {
      throw AppError.forbidden('Volunteer account is pending admin approval', 'VOLUNTEER_NOT_APPROVED');
    }
    return report;
  }
  throw AppError.forbidden('You are not allowed to view this report');
}

/**
 * Atomic assignment accept: only succeeds if status is still submitted or under_review.
 * Returns HTTP 409 Conflict if another responder accepted first.
 */
async function acceptReport(user, id) {
  const { oldStatus } = await db.withTransaction(async (client) => {
    const updated = await client.query(
      `WITH prev AS (
         SELECT id, status AS old_status
         FROM reports
         WHERE id = $1
       )
       UPDATE reports r
       SET status = 'assigned',
           assigned_volunteer_id = $2,
           updated_at = NOW()
       FROM prev
       WHERE r.id = prev.id
         AND r.status IN ('submitted', 'under_review')
       RETURNING r.id, prev.old_status`,
      [id, user.id],
    );

    if (!updated.rows[0]) {
      const exists = await client.query('SELECT id FROM reports WHERE id = $1', [id]);
      if (!exists.rows[0]) throw AppError.notFound('Report not found');
      throw AppError.conflict(
        'Report has already been assigned or is no longer open',
        'REPORT_ALREADY_ASSIGNED',
      );
    }

    const prevStatus = updated.rows[0].old_status;

    await client.query(
      `INSERT INTO assignments (report_id, volunteer_id)
       VALUES ($1, $2)
       ON CONFLICT (report_id)
       DO UPDATE SET volunteer_id = EXCLUDED.volunteer_id, accepted_at = NOW()`,
      [id, user.id],
    );

    await client.query(
      `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
       VALUES ($1, $2, $3, 'assigned', 'Accepted by responder')`,
      [id, user.id, prevStatus],
    );

    return { oldStatus: prevStatus };
  });

  const detail = await getReportDetail(user, id);
  socketService.emitReportStatusChanged(detail, {
    oldStatus,
    newStatus: 'assigned',
    note: 'Accepted by responder',
  });
  void notificationService.notifyReportStatusChanged(detail, {
    oldStatus,
    newStatus: 'assigned',
    note: 'Accepted by responder',
  });
  return detail;
}

async function getReportDetail(user, id) {
  const report = await getAuthorizedReport(user, id);
  const { rows } = await db.query(
    `SELECT id, changed_by, old_status, new_status, note, created_at
     FROM report_status_history WHERE report_id = $1 ORDER BY created_at, id`,
    [id],
  );
  return {
    ...report,
    image_urls: (report.images || []).map((img) => img.url),
    media: report.media || (report.images || []).map((img) => ({
      url: img.url,
      media_type: img.media_type || 'image',
    })),
    status_history: rows,
  };
}

function isTransitionAllowed(role, currentStatus, nextStatus) {
  const standardAllowed = BASE_TRANSITIONS[currentStatus] || [];
  if (standardAllowed.includes(nextStatus)) return true;
  if (role === 'admin' && !TERMINAL_STATUSES.has(currentStatus) && (nextStatus === 'rejected' || nextStatus === 'flagged')) {
    return true;
  }
  return false;
}

async function updateReportStatus(user, id, { status: nextStatus, note, volunteer_id: volunteerId }) {
  let oldStatus = null;
  await db.withTransaction(async (client) => {
    const { rows } = await client.query(
      'SELECT id, status, assigned_volunteer_id, is_flagged FROM reports WHERE id = $1 FOR UPDATE',
      [id],
    );
    const report = rows[0];
    if (!report) throw AppError.notFound('Report not found');
    oldStatus = report.status;

    if (user.role !== 'admin') {
      if (ADMIN_ONLY_TARGET_STATUSES.has(nextStatus)) {
        throw AppError.forbidden(`Only an admin can transition a report to "${nextStatus}"`);
      }
      if (report.assigned_volunteer_id !== user.id) {
        throw AppError.forbidden('You can only update reports assigned to you');
      }
    }

    if (!isTransitionAllowed(user.role, report.status, nextStatus)) {
      throw AppError.badRequest(
        `Invalid status transition from "${report.status}" to "${nextStatus}"`,
        'INVALID_STATUS_TRANSITION',
      );
    }

    let nextVolunteerId = report.assigned_volunteer_id;
    if (nextStatus === 'assigned') {
      const targetVolunteerId = volunteerId || report.assigned_volunteer_id;
      if (!targetVolunteerId) {
        throw AppError.badRequest('volunteer_id is required when assigning a report');
      }
      const vol = await client.query('SELECT id, role, is_approved FROM users WHERE id = $1', [targetVolunteerId]);
      if (!vol.rows[0]) throw AppError.notFound('Target volunteer user not found');
      if (vol.rows[0].role !== 'volunteer' || !vol.rows[0].is_approved) {
        throw AppError.badRequest('Target user must be an approved volunteer');
      }
      nextVolunteerId = targetVolunteerId;

      await client.query(
        `INSERT INTO assignments (report_id, volunteer_id)
         VALUES ($1, $2)
         ON CONFLICT (report_id)
         DO UPDATE SET volunteer_id = EXCLUDED.volunteer_id, accepted_at = NOW()`,
        [id, nextVolunteerId],
      );
    }

    const nextFlagged = nextStatus === 'flagged' ? true : report.is_flagged;

    await client.query(
      `UPDATE reports
       SET status = $2,
           assigned_volunteer_id = $3,
           is_flagged = $4
       WHERE id = $1`,
      [id, nextStatus, nextVolunteerId, nextFlagged],
    );

    await client.query(
      `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
       VALUES ($1, $2, $3, $4, $5)`,
      [id, user.id, report.status, nextStatus, note ?? null],
    );
  });

  const detail = await getReportDetail(user, id);
  socketService.emitReportStatusChanged(detail, {
    oldStatus,
    newStatus: nextStatus,
    note,
  });
  void notificationService.notifyReportStatusChanged(detail, {
    oldStatus,
    newStatus: nextStatus,
    note,
  });
  return detail;
}

/** Only the owner or an admin may attach images. Runs before multer so nothing is written otherwise. */
async function assertCanUploadImages(user, id) {
  const { rows } = await db.query('SELECT user_id FROM reports WHERE id = $1', [id]);
  if (!rows[0]) throw AppError.notFound('Report not found');
  if (rows[0].user_id !== user.id && user.role !== 'admin') {
    throw AppError.forbidden('Only the report owner or an admin can upload images');
  }
}

async function addImages(reportId, fileEntries) {
  const normalized = fileEntries.map((entry) =>
    typeof entry === 'string'
      ? { filename: entry, mediaType: 'image' }
      : { filename: entry.filename, mediaType: entry.mediaType === 'video' ? 'video' : 'image' },
  );
  const fileNames = normalized.map((e) => e.filename);
  const mediaTypes = normalized.map((e) => e.mediaType);

  return db.withTransaction(async (client) => {
    // Lock the report row so concurrent uploads can't exceed the per-report limit.
    await client.query('SELECT id FROM reports WHERE id = $1 FOR UPDATE', [reportId]);
    const { rows } = await client.query('SELECT COUNT(*)::int AS n FROM report_images WHERE report_id = $1', [reportId]);
    if (rows[0].n + fileNames.length > MAX_FILES) {
      throw AppError.badRequest(
        `A report can have at most ${MAX_FILES} media files (currently ${rows[0].n})`,
        'TOO_MANY_FILES',
      );
    }
    const inserted = await client.query(
      `INSERT INTO report_images (report_id, file_path, media_type)
       SELECT $1, u.file_path, u.media_type
       FROM unnest($2::text[], $3::text[]) AS u(file_path, media_type)
       RETURNING id, '/uploads/' || file_path AS url, media_type, created_at`,
      [reportId, fileNames, mediaTypes],
    );
    return inserted.rows;
  });
}

module.exports = {
  findById,
  createReport,
  listMine,
  listAssigned,
  listResponderFeed,
  acceptReport,
  getReportDetail,
  isTransitionAllowed,
  updateReportStatus,
  assertCanUploadImages,
  addImages,
};
