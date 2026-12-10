const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

function loadLocalEnvIfNeeded() {
  if (process.env.DATABASE_URL && process.env.JWT_ACCESS_SECRET) return;
  const envPath = path.resolve(__dirname, '../../.env');
  if (!fs.existsSync(envPath)) return;
  const lines = fs.readFileSync(envPath, 'utf8').split(/\r?\n/);
  const kv = {};
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const eq = trimmed.indexOf('=');
    if (eq === -1) continue;
    kv[trimmed.slice(0, eq).trim()] = trimmed.slice(eq + 1).trim();
  }
  if (!process.env.DATABASE_URL) {
    const user = kv.POSTGRES_USER || 'disasterconnect';
    const pass = kv.POSTGRES_PASSWORD || 'disasterconnect';
    const dbName = kv.POSTGRES_DB || 'disasterconnect';
    process.env.DATABASE_URL = `postgres://${encodeURIComponent(user)}:${encodeURIComponent(pass)}@127.0.0.1:5433/${dbName}`;
  }
  if (!process.env.JWT_ACCESS_SECRET && kv.JWT_ACCESS_SECRET) {
    process.env.JWT_ACCESS_SECRET = kv.JWT_ACCESS_SECRET;
  }
  process.env.NODE_ENV = 'test';
  process.env.LOG_LEVEL = 'error';
}

loadLocalEnvIfNeeded();

const request = require('supertest');
const app = require('../../src/app');
const db = require('../../src/db/pool');
const { recomputeOpenReportPriorities } = require('../../src/modules/reports/priority');

describe('Phase 3 Steps C & D: Responder Feed, Atomic Accept, Priority Override & Admin Stats', () => {
  let citizenToken;
  let volunteerToken;
  let pendingVolunteerToken;
  let adminToken;
  const createdClientUuids = [];

  beforeAll(async () => {
    const login = async (email, password) => {
      const res = await request(app).post('/auth/login').send({ email, password });
      expect(res.status).toBe(200);
      return res.body.access_token;
    };

    citizenToken = await login('citizen1@disasterconnect.dev', process.env.SEED_CITIZEN_PASSWORD || 'Citizen@123');
    volunteerToken = await login('volunteer@disasterconnect.dev', process.env.SEED_VOLUNTEER_PASSWORD || 'Volunteer@123');
    pendingVolunteerToken = await login(
      'pending.volunteer@disasterconnect.dev',
      process.env.SEED_VOLUNTEER_PASSWORD || 'Volunteer@123',
    );
    adminToken = await login('admin@disasterconnect.dev', process.env.SEED_ADMIN_PASSWORD || 'Admin@12345');
  });

  afterAll(async () => {
    if (createdClientUuids.length > 0) {
      await db.query('DELETE FROM reports WHERE client_uuid = ANY($1::uuid[])', [createdClientUuids]);
    }
    await db.pool.end();
  });

  test('enforces RBAC on GET /reports, filters by category & near, and sorts by priority_score DESC', async () => {
    const medicalUuid = crypto.randomUUID();
    const roadUuid = crypto.randomUUID();
    createdClientUuids.push(medicalUuid, roadUuid);

    const medRes = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        client_uuid: medicalUuid,
        category: 'medical',
        description: 'Urgent medical emergency at Osmani Medical Hospital gate',
        lat: 24.9016,
        lng: 91.8529,
      });
    expect(medRes.status).toBe(201);
    expect(medRes.body.priority_score).toBeGreaterThanOrEqual(50);

    const roadRes = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        client_uuid: roadUuid,
        category: 'road_blockage',
        description: 'Fallen branches near Tilagarh Eco Park entrance road',
        lat: 24.9090,
        lng: 91.9080,
      });
    expect(roadRes.status).toBe(201);
    expect(roadRes.body.priority_score).toBeLessThan(medRes.body.priority_score);

    // Citizen and unapproved volunteer are blocked
    const citFeed = await request(app).get('/reports').set('Authorization', `Bearer ${citizenToken}`);
    expect(citFeed.status).toBe(403);

    const pendFeed = await request(app).get('/reports').set('Authorization', `Bearer ${pendingVolunteerToken}`);
    expect(pendFeed.status).toBe(403);
    expect(pendFeed.body.error.code).toBe('VOLUNTEER_NOT_APPROVED');

    // Approved volunteer receives prioritized feed with filters
    const feedRes = await request(app)
      .get('/reports?near=24.9016,91.8529,2&priority_min=40&page=1&limit=50')
      .set('Authorization', `Bearer ${volunteerToken}`);

    expect(feedRes.status).toBe(200);
    expect(feedRes.body.meta.page).toBe(1);
    expect(feedRes.body.data.some((r) => r.id === medRes.body.id)).toBe(true);
    expect(feedRes.body.data.some((r) => r.id === roadRes.body.id)).toBe(false);

    // Check global sort ordering priority_score DESC
    const allFeed = await request(app)
      .get('/reports?limit=50')
      .set('Authorization', `Bearer ${volunteerToken}`);
    expect(allFeed.status).toBe(200);
    for (let i = 1; i < allFeed.body.data.length; i++) {
      expect(allFeed.body.data[i - 1].priority_score).toBeGreaterThanOrEqual(
        allFeed.body.data[i].priority_score,
      );
    }
  });

  test('concurrency: simultaneous POST /reports/:id/accept returns exactly one 200 and one 409', async () => {
    const raceUuid = crypto.randomUUID();
    createdClientUuids.push(raceUuid);

    const created = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        client_uuid: raceUuid,
        category: 'fire',
        description: 'Concurrency race test electrical fire near Zindabazar',
        lat: 24.8965,
        lng: 91.8705,
      });
    expect(created.status).toBe(201);
    const reportId = created.body.id;

    // Fire two simultaneous accept requests (approved volunteer + admin)
    const [respA, respB] = await Promise.all([
      request(app)
        .post(`/reports/${reportId}/accept`)
        .set('Authorization', `Bearer ${volunteerToken}`),
      request(app)
        .post(`/reports/${reportId}/accept`)
        .set('Authorization', `Bearer ${adminToken}`),
    ]);

    const statuses = [respA.status, respB.status].sort((a, b) => a - b);
    expect(statuses).toEqual([200, 409]);

    const winner = respA.status === 200 ? respA : respB;
    const loser = respA.status === 409 ? respA : respB;
    expect(winner.body.status).toBe('assigned');
    expect(loser.body.error.code).toBe('REPORT_ALREADY_ASSIGNED');

    const assignmentsCount = await db.query(
      'SELECT COUNT(*)::int AS total FROM assignments WHERE report_id = $1',
      [reportId],
    );
    expect(assignmentsCount.rows[0].total).toBe(1);
  });

  test('admin priority override sets priority_overridden and is preserved across recompute; GET /admin/stats works', async () => {
    const overrideUuid = crypto.randomUUID();
    createdClientUuids.push(overrideUuid);

    const created = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        client_uuid: overrideUuid,
        category: 'other',
        description: 'Manual priority override verification report near Amberkhana',
        lat: 24.9045,
        lng: 91.8712,
      });
    expect(created.status).toBe(201);

    const patchRes = await request(app)
      .patch(`/admin/reports/${created.body.id}/priority`)
      .set('Authorization', `Bearer ${adminToken}`)
      .send({ priority_score: 92, note: 'VIP shelter access blocked' });
    expect(patchRes.status).toBe(200);
    expect(patchRes.body.priority_score).toBe(92);

    await recomputeOpenReportPriorities();

    const afterRecompute = await db.query(
      'SELECT priority_score, priority_overridden FROM reports WHERE id = $1',
      [created.body.id],
    );
    expect(afterRecompute.rows[0].priority_overridden).toBe(true);
    expect(afterRecompute.rows[0].priority_score).toBe(92);

    const statsDenied = await request(app)
      .get('/admin/stats')
      .set('Authorization', `Bearer ${volunteerToken}`);
    expect(statsDenied.status).toBe(403);

    const statsRes = await request(app)
      .get('/admin/stats')
      .set('Authorization', `Bearer ${adminToken}`);
    expect(statsRes.status).toBe(200);
    expect(statsRes.body.total_reports).toBeGreaterThanOrEqual(1);
    expect(typeof statsRes.body.pending_volunteers).toBe('number');
    expect(statsRes.body.reports_by_status).toBeTruthy();
    expect(statsRes.body.reports_by_category).toBeTruthy();
  });
});
