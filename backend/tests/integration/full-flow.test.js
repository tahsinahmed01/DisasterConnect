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

describe('Phase 4 Full Backend Integration: Auth, RBAC, Report Workflow, Analytics & Docs', () => {
  let citizenToken;
  let citizen2Token;
  let volunteerToken;
  let pendingVolunteerToken;
  let adminToken;
  const createdUserEmails = [];
  const createdClientUuids = [];

  beforeAll(async () => {
    const login = async (email, password) => {
      const res = await request(app).post('/auth/login').send({ email, password });
      expect(res.status).toBe(200);
      return res.body.access_token;
    };

    citizenToken = await login('citizen1@disasterconnect.dev', process.env.SEED_CITIZEN_PASSWORD || 'Citizen@123');
    citizen2Token = await login('citizen2@disasterconnect.dev', process.env.SEED_CITIZEN_PASSWORD || 'Citizen@123');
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
    if (createdUserEmails.length > 0) {
      await db.query('DELETE FROM users WHERE email = ANY($1::text[])', [createdUserEmails]);
    }
    await db.pool.end();
  });

  test('auth register, duplicate rejection, login, refresh rotation, and logout revocation', async () => {
    const uniqueEmail = `phase4-${Date.now()}@disasterconnect.dev`;
    const volEmail = `phase4-vol-${Date.now()}@disasterconnect.dev`;
    createdUserEmails.push(uniqueEmail, volEmail);

    const regCitizen = await request(app).post('/auth/register').send({
      name: 'Phase 4 Citizen',
      email: uniqueEmail,
      phone: '+8801711112233',
      password: 'Password123',
      role: 'citizen',
    });
    expect(regCitizen.status).toBe(201);
    expect(regCitizen.body.user.is_approved).toBe(true);
    expect(regCitizen.body.user).not.toHaveProperty('password_hash');

    const regVol = await request(app).post('/auth/register').send({
      name: 'Phase 4 Volunteer',
      email: volEmail,
      password: 'Password123',
      role: 'volunteer',
    });
    expect(regVol.status).toBe(201);
    expect(regVol.body.user.is_approved).toBe(true);

    const dupReg = await request(app).post('/auth/register').send({
      name: 'Duplicate',
      email: uniqueEmail,
      password: 'Password123',
    });
    expect(dupReg.status).toBe(409);

    const badLogin = await request(app).post('/auth/login').send({
      email: uniqueEmail,
      password: 'WrongPassword1',
    });
    expect(badLogin.status).toBe(401);

    const loginRes = await request(app).post('/auth/login').send({
      email: uniqueEmail,
      password: 'Password123',
    });
    expect(loginRes.status).toBe(200);
    expect(typeof loginRes.body.access_token).toBe('string');
    expect(typeof loginRes.body.refresh_token).toBe('string');

    const refreshRes = await request(app).post('/auth/refresh').send({
      refresh_token: loginRes.body.refresh_token,
    });
    expect(refreshRes.status).toBe(200);
    expect(refreshRes.body.refresh_token).not.toBe(loginRes.body.refresh_token);

    // Old refresh token was rotated & must now be rejected
    const replayRes = await request(app).post('/auth/refresh').send({
      refresh_token: loginRes.body.refresh_token,
    });
    expect(replayRes.status).toBe(401);

    const logoutRes = await request(app).post('/auth/logout').send({
      refresh_token: refreshRes.body.refresh_token,
    });
    expect(logoutRes.status).toBe(204);

    const afterLogoutRefresh = await request(app).post('/auth/refresh').send({
      refresh_token: refreshRes.body.refresh_token,
    });
    expect(afterLogoutRefresh.status).toBe(401);
  });

  test('report creation idempotency and RBAC isolation across citizen, pending volunteer, volunteer, admin', async () => {
    const clientUuid = crypto.randomUUID();
    createdClientUuids.push(clientUuid);

    const invalidRes = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        client_uuid: clientUuid,
        category: 'flood',
        description: 'short',
        lat: 24.89,
        lng: 91.87,
      });
    expect(invalidRes.status).toBe(400);

    const payload = {
      client_uuid: clientUuid,
      category: 'fire',
      description: 'Electrical transformer fire near Amberkhana point intersection',
      lat: 24.9045,
      lng: 91.8698,
    };

    const first = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send(payload);
    expect(first.status).toBe(201);

    const retry = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send(payload);
    expect(retry.status).toBe(200);
    expect(retry.body.id).toBe(first.body.id);

    // Citizen cannot read another citizen's report or responder feed or admin stats
    const otherCitizenRead = await request(app)
      .get(`/reports/${first.body.id}`)
      .set('Authorization', `Bearer ${citizen2Token}`);
    expect(otherCitizenRead.status).toBe(403);

    const citizenFeed = await request(app)
      .get('/reports')
      .set('Authorization', `Bearer ${citizenToken}`);
    expect(citizenFeed.status).toBe(403);

    const citizenStats = await request(app)
      .get('/admin/stats')
      .set('Authorization', `Bearer ${citizenToken}`);
    expect(citizenStats.status).toBe(403);

    // Registered/seeded volunteers have immediate responder feed access,
    // while still remaining blocked from admin-only endpoints.
    const volunteerFeed = await request(app)
      .get('/reports')
      .set('Authorization', `Bearer ${pendingVolunteerToken}`);
    expect(volunteerFeed.status).toBe(200);

    const pendingVolunteerStats = await request(app)
      .get('/admin/stats')
      .set('Authorization', `Bearer ${pendingVolunteerToken}`);
    expect(pendingVolunteerStats.status).toBe(403);

    // Approved volunteer can read feed but cannot access admin stats
    const volunteerStats = await request(app)
      .get('/admin/stats')
      .set('Authorization', `Bearer ${volunteerToken}`);
    expect(volunteerStats.status).toBe(403);
  });

  test('GET /admin/stats returns category/status/14-day counts, response & resolution minutes, volunteers, and top areas', async () => {
    const clientUuid = crypto.randomUUID();
    createdClientUuids.push(clientUuid);

    const createRes = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        client_uuid: clientUuid,
        category: 'medical',
        description: 'Medical emergency requiring ambulance support in Sylhet Zindabazar',
        lat: 24.8949,
        lng: 91.8687,
      });
    expect(createRes.status).toBe(201);
    const reportId = createRes.body.id;

    const acceptRes = await request(app)
      .post(`/reports/${reportId}/accept`)
      .set('Authorization', `Bearer ${volunteerToken}`);
    expect(acceptRes.status).toBe(200);

    const inProgressRes = await request(app)
      .patch(`/reports/${reportId}/status`)
      .set('Authorization', `Bearer ${volunteerToken}`)
      .send({ status: 'in_progress', note: 'Ambulance dispatched' });
    expect(inProgressRes.status).toBe(200);

    const resolvedRes = await request(app)
      .patch(`/reports/${reportId}/status`)
      .set('Authorization', `Bearer ${volunteerToken}`)
      .send({ status: 'resolved', note: 'Patient stabilized at hospital' });
    expect(resolvedRes.status).toBe(200);

    const statsRes = await request(app)
      .get('/admin/stats')
      .set('Authorization', `Bearer ${adminToken}`);
    expect(statsRes.status).toBe(200);

    const stats = statsRes.body;
    expect(stats.total_reports).toBeGreaterThanOrEqual(1);
    expect(stats.active_approved_volunteers).toBeGreaterThanOrEqual(1);
    expect(stats.reports_by_category.medical).toBeGreaterThanOrEqual(1);
    expect(stats.reports_by_status.resolved).toBeGreaterThanOrEqual(1);
    expect(Array.isArray(stats.reports_per_day)).toBe(true);
    expect(stats.reports_per_day).toHaveLength(14);
    expect(stats.reports_per_day.every((d) => typeof d.date === 'string' && typeof d.count === 'number')).toBe(true);
    expect(stats.reports_per_day[13].count).toBeGreaterThanOrEqual(1);
    expect(typeof stats.avg_response_minutes).toBe('number');
    expect(stats.avg_response_minutes).toBeGreaterThanOrEqual(0);
    expect(typeof stats.avg_resolution_minutes).toBe('number');
    expect(stats.avg_resolution_minutes).toBeGreaterThanOrEqual(0);
    expect(Array.isArray(stats.top_affected_areas)).toBe(true);
    expect(stats.top_affected_areas.length).toBeGreaterThanOrEqual(1);
    expect(stats.top_affected_areas.length).toBeLessThanOrEqual(5);
    expect(typeof stats.top_affected_areas[0].lat).toBe('number');
    expect(typeof stats.top_affected_areas[0].lng).toBe('number');
    expect(typeof stats.top_affected_areas[0].count).toBe('number');
  });

  test('serves interactive Swagger UI at GET /docs/ and JSON spec at GET /docs.json', async () => {
    const docsHtml = await request(app).get('/docs/');
    expect(docsHtml.status).toBe(200);
    expect(docsHtml.headers['content-type']).toContain('text/html');
    expect(docsHtml.text.toLowerCase()).toContain('swagger');

    const docsJson = await request(app).get('/docs.json');
    expect(docsJson.status).toBe(200);
    expect(docsJson.body.openapi).toBe('3.0.3');
    expect(docsJson.body.paths['/admin/stats']).toBeDefined();
  });
});
