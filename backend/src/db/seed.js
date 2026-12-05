// Idempotent development seed: 1 admin, 1 approved volunteer, 1 unapproved volunteer,
// 2 citizens, plus two sample reports (one assigned to the approved volunteer).
// Re-running resets these accounts' passwords/roles but never duplicates rows.
const bcrypt = require('bcrypt');
const env = require('../config/env');
const logger = require('../config/logger');
const { pool, withTransaction } = require('./pool');

const passwords = {
  admin: process.env.SEED_ADMIN_PASSWORD || 'Admin@12345',
  volunteer: process.env.SEED_VOLUNTEER_PASSWORD || 'Volunteer@123',
  citizen: process.env.SEED_CITIZEN_PASSWORD || 'Citizen@123',
};

const USERS = [
  { key: 'admin', name: 'System Admin', email: 'admin@disasterconnect.dev', phone: '+8801700000001', role: 'admin', is_approved: true, password: passwords.admin },
  { key: 'volunteer', name: 'Rahim Volunteer', email: 'volunteer@disasterconnect.dev', phone: '+8801700000002', role: 'volunteer', is_approved: true, password: passwords.volunteer },
  { key: 'pendingVolunteer', name: 'Karim Pending', email: 'pending.volunteer@disasterconnect.dev', phone: '+8801700000003', role: 'volunteer', is_approved: false, password: passwords.volunteer },
  { key: 'citizen1', name: 'Ayesha Citizen', email: 'citizen1@disasterconnect.dev', phone: '+8801700000004', role: 'citizen', is_approved: true, password: passwords.citizen },
  { key: 'citizen2', name: 'Tanvir Citizen', email: 'citizen2@disasterconnect.dev', phone: '+8801700000005', role: 'citizen', is_approved: true, password: passwords.citizen },
];

// Fixed client UUIDs keep the sample reports idempotent across runs.
const REPORTS = [
  {
    client_uuid: '6f1c2d3e-4b5a-4c6d-8e7f-90a1b2c3d4e5',
    owner: 'citizen1',
    category: 'flood',
    description: 'Water level rising fast near Mirpur 10 roundabout, several houses flooded.',
    lat: 23.8069,
    lng: 90.3687,
    assignTo: 'volunteer',
  },
  {
    client_uuid: '7a2b3c4d-5e6f-4a7b-9c8d-01e2f3a4b5c6',
    owner: 'citizen2',
    category: 'road_blockage',
    description: 'Large tree fallen across the road at Dhanmondi 27, cars cannot pass.',
    lat: 23.7561,
    lng: 90.3742,
    assignTo: null,
  },
];

async function seed() {
  await withTransaction(async (client) => {
    const ids = {};
    for (const u of USERS) {
      const hash = await bcrypt.hash(u.password, env.BCRYPT_ROUNDS);
      const { rows } = await client.query(
        `INSERT INTO users (name, email, phone, password_hash, role, is_approved)
         VALUES ($1, $2, $3, $4, $5, $6)
         ON CONFLICT (email) DO UPDATE
           SET name = EXCLUDED.name, phone = EXCLUDED.phone, password_hash = EXCLUDED.password_hash,
               role = EXCLUDED.role, is_approved = EXCLUDED.is_approved
         RETURNING id`,
        [u.name, u.email, u.phone, hash, u.role, u.is_approved],
      );
      ids[u.key] = rows[0].id;
      logger.info(`Seeded ${u.role}${u.role === 'volunteer' && !u.is_approved ? ' (unapproved)' : ''}: ${u.email}`);
    }

    for (const r of REPORTS) {
      const { rows } = await client.query(
        `INSERT INTO reports (client_uuid, user_id, category, description, location)
         VALUES ($1, $2, $3, $4, ST_SetSRID(ST_MakePoint($5, $6), 4326)::geography)
         ON CONFLICT (client_uuid) DO NOTHING
         RETURNING id`,
        [r.client_uuid, ids[r.owner], r.category, r.description, r.lng, r.lat],
      );
      if (!rows[0]) continue; // already seeded
      const reportId = rows[0].id;
      await client.query(
        `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
         VALUES ($1, $2, NULL, 'submitted', 'Report submitted')`,
        [reportId, ids[r.owner]],
      );
      if (r.assignTo) {
        await client.query(
          "UPDATE reports SET status = 'assigned', assigned_volunteer_id = $2 WHERE id = $1",
          [reportId, ids[r.assignTo]],
        );
        await client.query(
          `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
           VALUES ($1, $2, 'submitted', 'assigned', 'Assigned to volunteer by admin (seed)')`,
          [reportId, ids.admin],
        );
      }
      logger.info(`Seeded sample report ${r.client_uuid} (${r.category})`);
    }
  });
}

seed()
  .then(() => {
    logger.info('Seed complete');
    return pool.end();
  })
  .catch(async (err) => {
    logger.error(`Seed failed: ${err.message}`);
    await pool.end();
    process.exit(1);
  });
