const db = require('../../db/pool');
const AppError = require('../../utils/AppError');
const notificationService = require('../../services/notification.service');

const ANNOUNCEMENT_COLUMNS = 'id, title, body, severity, created_by, is_published, published_at, created_at';

async function listAnnouncements({ publishedOnly, limit, offset }) {
  const whereSql = publishedOnly ? 'WHERE is_published = TRUE' : '';
  const orderSql = publishedOnly
    ? 'ORDER BY COALESCE(published_at, created_at) DESC, id ASC'
    : 'ORDER BY created_at DESC, id ASC';

  const [page, count] = await Promise.all([
    db.query(
      `SELECT ${ANNOUNCEMENT_COLUMNS} FROM announcements ${whereSql} ${orderSql} LIMIT $1 OFFSET $2`,
      [limit, offset],
    ),
    db.query(`SELECT COUNT(*)::int AS total FROM announcements ${whereSql}`),
  ]);

  return { data: page.rows, meta: { limit, offset, total: count.rows[0].total } };
}

function listPublished(pagination) {
  return listAnnouncements({ publishedOnly: true, ...pagination });
}

function listAll(pagination) {
  return listAnnouncements({ publishedOnly: false, ...pagination });
}

async function createAnnouncement(adminUser, { title, body, severity, is_published: isPublished }) {
  const { rows } = await db.query(
    `INSERT INTO announcements (title, body, severity, created_by, is_published, published_at)
     VALUES ($1, $2, $3, $4, $5, CASE WHEN $5::boolean THEN NOW() ELSE NULL END)
     RETURNING ${ANNOUNCEMENT_COLUMNS}`,
    [title, body, severity, adminUser.id, isPublished],
  );
  if (rows[0].is_published) {
    void notificationService.notifyPublishedAnnouncement(rows[0]);
  }
  return rows[0];
}

async function updateAnnouncement(id, { title, body, severity }) {
  const { rows } = await db.query(
    `UPDATE announcements
     SET title    = COALESCE($2::varchar, title),
         body     = COALESCE($3::text, body),
         severity = COALESCE($4::varchar, severity)
     WHERE id = $1
     RETURNING ${ANNOUNCEMENT_COLUMNS}`,
    [id, title ?? null, body ?? null, severity ?? null],
  );
  if (!rows[0]) throw AppError.notFound('Announcement not found');
  return rows[0];
}

async function setPublished(id, isPublished) {
  const { rows } = await db.query(
    `UPDATE announcements
     SET is_published = $2,
         published_at = CASE WHEN $2::boolean THEN COALESCE(published_at, NOW()) ELSE NULL END
     WHERE id = $1
     RETURNING ${ANNOUNCEMENT_COLUMNS}`,
    [id, isPublished],
  );
  if (!rows[0]) throw AppError.notFound('Announcement not found');
  if (rows[0].is_published) {
    void notificationService.notifyPublishedAnnouncement(rows[0]);
  }
  return rows[0];
}

async function deleteAnnouncement(id) {
  const { rowCount } = await db.query('DELETE FROM announcements WHERE id = $1', [id]);
  if (!rowCount) throw AppError.notFound('Announcement not found');
}

module.exports = {
  listPublished,
  listAll,
  createAnnouncement,
  updateAnnouncement,
  setPublished,
  deleteAnnouncement,
};
