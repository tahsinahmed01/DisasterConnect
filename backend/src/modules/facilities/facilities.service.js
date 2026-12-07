const db = require('../../db/pool');
const AppError = require('../../utils/AppError');

const FACILITY_SELECT = `
  SELECT id, name, type,
         ST_Y(location::geometry) AS lat,
         ST_X(location::geometry) AS lng,
         address, capacity, phone, is_active, created_at, updated_at
  FROM facilities`;

async function listFacilities({ type, active_only: activeOnly, limit, offset }) {
  const conditions = [];
  const params = [];

  if (activeOnly) {
    conditions.push('is_active = TRUE');
  }
  if (type) {
    params.push(type);
    conditions.push(`type = $${params.length}`);
  }

  const whereSql = conditions.length ? `WHERE ${conditions.join(' AND ')}` : '';

  const [page, count] = await Promise.all([
    db.query(
      `${FACILITY_SELECT} ${whereSql} ORDER BY name ASC, id ASC
       LIMIT $${params.length + 1} OFFSET $${params.length + 2}`,
      [...params, limit, offset],
    ),
    db.query(`SELECT COUNT(*)::int AS total FROM facilities ${whereSql}`, params),
  ]);

  return { data: page.rows, meta: { limit, offset, total: count.rows[0].total } };
}

async function findNearby({ lat, lng, radius_km: radiusKm, type, limit }) {
  const radiusMeters = radiusKm * 1000;
  const params = [lng, lat, radiusMeters];
  let typeClause = '';
  if (type) {
    params.push(type);
    typeClause = `AND type = $${params.length}`;
  }
  params.push(limit);

  const { rows } = await db.query(
    `SELECT id, name, type,
            ST_Y(location::geometry) AS lat,
            ST_X(location::geometry) AS lng,
            address, capacity, phone, is_active, created_at, updated_at,
            ROUND(ST_Distance(location, ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography)::numeric, 2)::float8 AS distance_m
     FROM facilities
     WHERE is_active = TRUE
       AND ST_DWithin(location, ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography, $3)
       ${typeClause}
     ORDER BY distance_m ASC, name ASC
     LIMIT $${params.length}`,
    params,
  );

  return {
    data: rows,
    meta: { lat, lng, radius_km: radiusKm, total: rows.length },
  };
}

async function createFacility({ name, type, lat, lng, address, capacity, phone, is_active: isActive }) {
  const { rows } = await db.query(
    `INSERT INTO facilities (name, type, location, address, capacity, phone, is_active)
     VALUES ($1, $2, ST_SetSRID(ST_MakePoint($3, $4), 4326)::geography, $5, $6, $7, $8)
     RETURNING id, name, type,
               ST_Y(location::geometry) AS lat,
               ST_X(location::geometry) AS lng,
               address, capacity, phone, is_active, created_at, updated_at`,
    [name, type, lng, lat, address ?? null, capacity ?? null, phone ?? null, isActive],
  );
  return rows[0];
}

async function updateFacility(id, body) {
  const hasLocation = body.lat !== undefined && body.lng !== undefined;
  const { rows } = await db.query(
    `UPDATE facilities
     SET name      = COALESCE($2::varchar, name),
         type      = COALESCE($3::varchar, type),
         location  = CASE WHEN $4::boolean THEN ST_SetSRID(ST_MakePoint($5::float8, $6::float8), 4326)::geography ELSE location END,
         address   = CASE WHEN $7::boolean THEN $8::text ELSE address END,
         capacity  = CASE WHEN $9::boolean THEN $10::int ELSE capacity END,
         phone     = CASE WHEN $11::boolean THEN $12::varchar ELSE phone END,
         is_active = COALESCE($13::boolean, is_active)
     WHERE id = $1
     RETURNING id, name, type,
               ST_Y(location::geometry) AS lat,
               ST_X(location::geometry) AS lng,
               address, capacity, phone, is_active, created_at, updated_at`,
    [
      id,
      body.name ?? null,
      body.type ?? null,
      hasLocation,
      body.lng ?? 0,
      body.lat ?? 0,
      body.address !== undefined,
      body.address ?? null,
      body.capacity !== undefined,
      body.capacity ?? null,
      body.phone !== undefined,
      body.phone ?? null,
      body.is_active ?? null,
    ],
  );
  if (!rows[0]) throw AppError.notFound('Facility not found');
  return rows[0];
}

async function deleteFacility(id) {
  const { rowCount } = await db.query('DELETE FROM facilities WHERE id = $1', [id]);
  if (!rowCount) throw AppError.notFound('Facility not found');
}

module.exports = {
  listFacilities,
  findNearby,
  createFacility,
  updateFacility,
  deleteFacility,
};
