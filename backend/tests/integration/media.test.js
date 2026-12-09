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
const { UPLOAD_DIR, MAX_IMAGE_SIZE } = require('../../src/middleware/upload.middleware');

describe('Media Evidence Upgrade: 10 MB Photos, 100 MB Videos & Magic-Byte Validation', () => {
  let citizenToken;
  let reportId;
  const createdClientUuids = [];
  const uploadedFilenames = [];

  beforeAll(async () => {
    const loginRes = await request(app).post('/auth/login').send({
      email: 'citizen1@disasterconnect.dev',
      password: process.env.SEED_CITIZEN_PASSWORD || 'Citizen@123',
    });
    expect(loginRes.status).toBe(200);
    citizenToken = loginRes.body.access_token;

    const clientUuid = crypto.randomUUID();
    createdClientUuids.push(clientUuid);
    const createRes = await request(app)
      .post('/reports')
      .set('Authorization', `Bearer ${citizenToken}`)
      .send({
        client_uuid: clientUuid,
        category: 'flood',
        description: 'Media evidence test report with high-res photo and video clip',
        lat: 24.8949,
        lng: 91.8687,
      });
    expect(createRes.status).toBe(201);
    reportId = createRes.body.id;
  });

  afterAll(async () => {
    for (const filename of uploadedFilenames) {
      fs.rmSync(path.join(UPLOAD_DIR, filename), { force: true });
    }
    if (createdClientUuids.length > 0) {
      await db.query('DELETE FROM reports WHERE client_uuid = ANY($1::uuid[])', [createdClientUuids]);
    }
    await db.pool.end();
  });

  test('accepts a 10 MB JPEG photo and returns media + backward-compatible image_urls', async () => {
    const exact10MbJpeg = Buffer.alloc(MAX_IMAGE_SIZE, 0);
    exact10MbJpeg[0] = 0xff;
    exact10MbJpeg[1] = 0xd8;
    exact10MbJpeg[2] = 0xff;
    exact10MbJpeg[3] = 0xe0;

    const uploadRes = await request(app)
      .post(`/reports/${reportId}/images`)
      .set('Authorization', `Bearer ${citizenToken}`)
      .attach('images', exact10MbJpeg, { filename: 'photo10mb.jpg', contentType: 'image/jpeg' });

    expect(uploadRes.status).toBe(201);
    expect(uploadRes.body.images).toHaveLength(1);
    expect(uploadRes.body.images[0].media_type).toBe('image');
    expect(uploadRes.body.media[0].media_type).toBe('image');
    uploadedFilenames.push(path.basename(uploadRes.body.images[0].url));

    const detailRes = await request(app)
      .get(`/reports/${reportId}`)
      .set('Authorization', `Bearer ${citizenToken}`);
    expect(detailRes.status).toBe(200);
    expect(detailRes.body.image_urls).toContain(uploadRes.body.images[0].url);
    expect(detailRes.body.media).toEqual(
      expect.arrayContaining([{ url: uploadRes.body.images[0].url, media_type: 'image' }]),
    );
  });

  test('rejects an image larger than 10 MB with 413 PAYLOAD_TOO_LARGE and cleans up disk', async () => {
    const beforeFiles = new Set(fs.readdirSync(UPLOAD_DIR));
    const oversizedJpeg = Buffer.alloc(MAX_IMAGE_SIZE + 1024, 0);
    oversizedJpeg[0] = 0xff;
    oversizedJpeg[1] = 0xd8;
    oversizedJpeg[2] = 0xff;

    const uploadRes = await request(app)
      .post(`/reports/${reportId}/images`)
      .set('Authorization', `Bearer ${citizenToken}`)
      .attach('images', oversizedJpeg, { filename: 'oversized.jpg', contentType: 'image/jpeg' });

    expect(uploadRes.status).toBe(413);
    expect(uploadRes.body.error.code).toBe('PAYLOAD_TOO_LARGE');

    // Allow async fs.rm callback to settle briefly, then confirm no leaked file remains.
    await new Promise((r) => setTimeout(r, 150));
    const afterFiles = fs.readdirSync(UPLOAD_DIR);
    expect(afterFiles.filter((f) => !beforeFiles.has(f))).toHaveLength(0);
  });

  test('accepts valid MP4 video upload and supports HTTP Range requests on /uploads', async () => {
    const mp4Header = Buffer.from([
      0x00, 0x00, 0x00, 0x18,
      0x66, 0x74, 0x79, 0x70, // 'ftyp'
      0x69, 0x73, 0x6f, 0x6d, // 'isom'
      0x00, 0x00, 0x02, 0x00,
      0x69, 0x73, 0x6f, 0x6d,
      0x6d, 0x70, 0x34, 0x31,
      0x00, 0x00, 0x00, 0x08,
      0x6d, 0x64, 0x61, 0x74,
    ]);

    const uploadRes = await request(app)
      .post(`/reports/${reportId}/images`)
      .set('Authorization', `Bearer ${citizenToken}`)
      .attach('images', mp4Header, { filename: 'evidence.mp4', contentType: 'video/mp4' });

    expect(uploadRes.status).toBe(201);
    expect(uploadRes.body.images).toHaveLength(1);
    expect(uploadRes.body.images[0].media_type).toBe('video');
    expect(uploadRes.body.images[0].url).toMatch(/\.mp4$/);
    uploadedFilenames.push(path.basename(uploadRes.body.images[0].url));

    const rangeRes = await request(app)
      .get(uploadRes.body.images[0].url)
      .set('Range', 'bytes=0-15');
    expect(rangeRes.status).toBe(206);
    expect(rangeRes.headers['accept-ranges']).toBe('bytes');
  });

  test('rejects spoofed text files claiming to be JPEG or MP4 with 415 UNSUPPORTED_MEDIA_TYPE', async () => {
    const fakePayload = Buffer.from('not-real-media-content-at-all');

    const badImg = await request(app)
      .post(`/reports/${reportId}/images`)
      .set('Authorization', `Bearer ${citizenToken}`)
      .attach('images', fakePayload, { filename: 'fake.jpg', contentType: 'image/jpeg' });
    expect(badImg.status).toBe(415);
    expect(badImg.body.error.code).toBe('UNSUPPORTED_MEDIA_TYPE');

    const badVid = await request(app)
      .post(`/reports/${reportId}/images`)
      .set('Authorization', `Bearer ${citizenToken}`)
      .attach('images', fakePayload, { filename: 'fake.mp4', contentType: 'video/mp4' });
    expect(badVid.status).toBe(415);
    expect(badVid.body.error.code).toBe('UNSUPPORTED_MEDIA_TYPE');
  });
});
