const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

// Allow running Jest directly on the host against the Docker PostgreSQL port (5433)
// as well as inside the api container where DATABASE_URL is already injected.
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

jest.setTimeout(20000);

describe('POST /sync/reports (Offline Batch Sync)', () => {
  let citizenToken;
  const createdClientUuids = [];

  beforeAll(async () => {
    const loginRes = await request(app)
      .post('/auth/login')
      .send({
        email: 'citizen1@disasterconnect.dev',
        password: process.env.SEED_CITIZEN_PASSWORD || 'Citizen@123',
      });

    expect(loginRes.status).toBe(200);
    citizenToken = loginRes.body.access_token;
    expect(citizenToken).toBeTruthy();
  });

  afterAll(async () => {
    if (createdClientUuids.length > 0) {
      await db.query('DELETE FROM reports WHERE client_uuid = ANY($1::uuid[])', [createdClientUuids]);
    }
    await db.pool.end();
  });

  test('rejects unauthenticated requests with 401', async () => {
    const res = await request(app)
      .post('/sync/reports')
      .send({ reports: [] });

    expect(res.status).toBe(401);
    expect(res.body.error.code).toBe('UNAUTHORIZED');
  });

  test('sending the exact same batch twice is idempotent and creates zero duplicates', async () => {
    const uuid1 = crypto.randomUUID();
    const uuid2 = crypto.randomUUID();
    createdClientUuids.push(uuid1, uuid2);

    const batch = {
      reports: [
        {
          client_uuid: uuid1,
          category: 'flood',
          description: 'Offline sync test: rising water near Keane Bridge Sylhet',
          latitude: 24.8861,
          longitude: 91.8682,
          created_at_client: new Date().toISOString(),
        },
        {
          client_uuid: uuid2,
          category: 'road_blockage',
          description: 'Offline sync test: fallen electric pole blocking Tilagarh road',
          latitude: 24.8995,
          longitude: 91.9012,
          created_at_client: new Date().toISOString(),
        },
      ],
    };

    const first = await request(app)
      .post('/sync/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send(batch);

    expect(first.status).toBe(200);
    expect(first.body.results).toHaveLength(2);
    expect(first.body.results[0]).toMatchObject({ client_uuid: uuid1, status: 'created' });
    expect(first.body.results[0].server_id).toBeTruthy();
    expect(first.body.results[1]).toMatchObject({ client_uuid: uuid2, status: 'created' });
    expect(first.body.results[1].server_id).toBeTruthy();

    const second = await request(app)
      .post('/sync/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send(batch);

    expect(second.status).toBe(200);
    expect(second.body.results).toHaveLength(2);
    expect(second.body.results[0]).toEqual({
      client_uuid: uuid1,
      status: 'already_exists',
      server_id: first.body.results[0].server_id,
    });
    expect(second.body.results[1]).toEqual({
      client_uuid: uuid2,
      status: 'already_exists',
      server_id: first.body.results[1].server_id,
    });

    const dbCount = await db.query(
      'SELECT COUNT(*)::int AS total FROM reports WHERE client_uuid = ANY($1::uuid[])',
      [[uuid1, uuid2]],
    );
    expect(dbCount.rows[0].total).toBe(2);

    const history = await db.query(
      'SELECT new_status, note FROM report_status_history WHERE report_id = $1 ORDER BY created_at',
      [first.body.results[0].server_id],
    );
    expect(history.rows.some((r) => r.new_status === 'submitted' && r.note === 'Report submitted')).toBe(true);
  });

  test('mixed batch (valid + already_exists + nearby duplicate + invalid) returns accurate per-item results', async () => {
    const validUuid = crypto.randomUUID();
    const nearbyDupUuid = crypto.randomUUID();
    const invalidDescUuid = crypto.randomUUID();
    createdClientUuids.push(validUuid, nearbyDupUuid);

    // Pre-create one report so we can test already_exists in the mixed batch
    const existingUuid = crypto.randomUUID();
    createdClientUuids.push(existingUuid);
    const seedRes = await request(app)
      .post('/sync/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        reports: [
          {
            client_uuid: existingUuid,
            category: 'medical',
            description: 'Pre-existing medical emergency near Shibganj point Sylhet',
            latitude: 24.8975,
            longitude: 91.8891,
          },
        ],
      });
    expect(seedRes.status).toBe(200);
    const existingServerId = seedRes.body.results[0].server_id;

    const mixedRes = await request(app)
      .post('/sync/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        reports: [
          {
            client_uuid: validUuid,
            category: 'fire',
            description: 'Mixed batch valid fire report near Subidbazar Sylhet',
            latitude: 24.9085,
            longitude: 91.8565,
            created_at_client: new Date().toISOString(),
          },
          {
            client_uuid: existingUuid,
            category: 'medical',
            description: 'Pre-existing medical emergency near Shibganj point Sylhet',
            latitude: 24.8975,
            longitude: 91.8891,
          },
          {
            // Same category & within ~15m of validUuid -> created & flagged as probable duplicate
            client_uuid: nearbyDupUuid,
            category: 'fire',
            description: 'Mixed batch nearby duplicate fire report at Subidbazar Sylhet',
            latitude: 24.9086,
            longitude: 91.8566,
          },
          {
            // Too short description -> invalid, must not fail the rest of the batch
            client_uuid: invalidDescUuid,
            category: 'fire',
            description: 'short',
            latitude: 24.90,
            longitude: 91.86,
          },
          {
            // Invalid UUID & out-of-range latitude -> invalid
            client_uuid: 'not-a-uuid',
            category: 'unknown_cat',
            description: 'Invalid payload with bad uuid and coordinates',
            latitude: 120.0,
            longitude: 91.86,
          },
        ],
      });

    expect(mixedRes.status).toBe(200);
    const { results } = mixedRes.body;
    expect(results).toHaveLength(5);

    expect(results[0]).toMatchObject({ client_uuid: validUuid, status: 'created' });
    expect(results[0].server_id).toBeTruthy();

    expect(results[1]).toEqual({
      client_uuid: existingUuid,
      status: 'already_exists',
      server_id: existingServerId,
    });

    expect(results[2]).toMatchObject({ client_uuid: nearbyDupUuid, status: 'created' });
    expect(results[2].server_id).toBeTruthy();

    expect(results[3]).toMatchObject({ client_uuid: invalidDescUuid, status: 'invalid' });
    expect(results[3].reason).toMatch(/description/i);

    expect(results[4]).toMatchObject({ client_uuid: 'not-a-uuid', status: 'invalid' });
    expect(results[4].reason).toBeTruthy();

    // Verify duplicate detection v1 flagged the nearby duplicate and recorded history note
    const dupRow = await db.query('SELECT is_flagged FROM reports WHERE id = $1', [results[2].server_id]);
    expect(dupRow.rows[0].is_flagged).toBe(true);

    const dupHistory = await db.query(
      'SELECT note FROM report_status_history WHERE report_id = $1',
      [results[2].server_id],
    );
    expect(dupHistory.rows.some((r) => r.note === 'Probable duplicate')).toBe(true);
  });
});
