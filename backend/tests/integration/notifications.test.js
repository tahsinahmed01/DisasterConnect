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
const firebaseConfig = require('../../src/config/firebase');
const notificationService = require('../../src/services/notification.service');

describe('Push Notifications & Device Token Deduplication', () => {
  let citizenToken;
  let citizenId;
  const testTokens = [];
  const savedFirebasePath = process.env.FIREBASE_SERVICE_ACCOUNT_PATH;

  beforeAll(async () => {
    const loginRes = await request(app)
      .post('/auth/login')
      .send({
        email: 'citizen1@disasterconnect.dev',
        password: process.env.SEED_CITIZEN_PASSWORD || 'Citizen@123',
      });

    expect(loginRes.status).toBe(200);
    citizenToken = loginRes.body.access_token;
    citizenId = loginRes.body.user.id;
  });

  afterEach(() => {
    if (savedFirebasePath === undefined) {
      delete process.env.FIREBASE_SERVICE_ACCOUNT_PATH;
    } else {
      process.env.FIREBASE_SERVICE_ACCOUNT_PATH = savedFirebasePath;
    }
    firebaseConfig._resetFirebaseForTests();
  });

  afterAll(async () => {
    if (testTokens.length > 0) {
      await db.query('DELETE FROM device_tokens WHERE fcm_token = ANY($1::text[])', [testTokens]);
    }
    await db.pool.end();
  });

  test('gracefully skips Firebase init and push sending when key path is missing', async () => {
    process.env.FIREBASE_SERVICE_ACCOUNT_PATH = './does-not-exist-firebase-key.json';
    firebaseConfig._resetFirebaseForTests();

    expect(firebaseConfig.isFirebaseEnabled()).toBe(false);
    expect(firebaseConfig.getMessaging()).toBeNull();

    const result = await notificationService.sendToTokens(['fake_token_1234567890'], {
      title: 'Test Alert',
      body: 'Fallback check',
    });

    expect(result).toEqual({
      skipped: true,
      sent: 0,
      failed: 0,
      removedTokens: 0,
    });
  });

  test('deduplicates repeated token registrations and replaces old token for same user/device_id', async () => {
    const deviceId = `device-${crypto.randomUUID()}`;
    const tokenA = `fcm-token-a-${crypto.randomUUID()}`;
    const tokenB = `fcm-token-b-${crypto.randomUUID()}`;
    testTokens.push(tokenA, tokenB);

    const first = await request(app)
      .post('/users/me/device-token')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({ fcm_token: tokenA, platform: 'android', device_id: deviceId });

    expect(first.status).toBe(200);
    expect(first.body.fcm_token).toBe(tokenA);
    expect(first.body.device_id).toBe(deviceId);

    // Repeating same token is idempotent
    const repeat = await request(app)
      .post('/users/me/device-token')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({ fcm_token: tokenA, platform: 'android', device_id: deviceId });

    expect(repeat.status).toBe(200);

    // Rotating to tokenB with same device_id replaces tokenA instead of leaving 2 rows
    const rotated = await request(app)
      .post('/users/me/device-token')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({ fcm_token: tokenB, platform: 'android', device_id: deviceId });

    expect(rotated.status).toBe(200);
    expect(rotated.body.fcm_token).toBe(tokenB);

    const rows = await db.query(
      'SELECT fcm_token FROM device_tokens WHERE user_id = $1 AND device_id = $2',
      [citizenId, deviceId],
    );
    expect(rows.rows).toHaveLength(1);
    expect(rows.rows[0].fcm_token).toBe(tokenB);
  });

  test('deletes unregistered tokens automatically when FCM returns registration-token-not-registered', async () => {
    const validToken = `valid-${crypto.randomUUID()}`;
    const staleToken = `stale-${crypto.randomUUID()}`;
    testTokens.push(validToken, staleToken);

    await request(app)
      .post('/users/me/device-token')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({ fcm_token: validToken, platform: 'android' });

    await request(app)
      .post('/users/me/device-token')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({ fcm_token: staleToken, platform: 'android' });

    const fakeMessaging = {
      sendEachForMulticast: async ({ tokens }) => ({
        successCount: 1,
        failureCount: 1,
        responses: tokens.map((t) =>
          t === staleToken
            ? { success: false, error: { code: 'messaging/registration-token-not-registered' } }
            : { success: true, messageId: 'msg-1' },
        ),
      }),
    };

    const result = await notificationService.sendToTokens(
      [validToken, staleToken],
      {
        title: 'Status Updated',
        body: 'Resolved',
        channelId: 'report_updates',
        data: { report_id: 'r-1' },
      },
      fakeMessaging,
    );

    expect(result).toEqual({
      skipped: false,
      sent: 1,
      failed: 1,
      removedTokens: 1,
    });

    const remaining = await db.query(
      'SELECT fcm_token FROM device_tokens WHERE fcm_token = ANY($1::text[])',
      [[validToken, staleToken]],
    );
    expect(remaining.rows.map((r) => r.fcm_token)).toEqual([validToken]);
  });
});
