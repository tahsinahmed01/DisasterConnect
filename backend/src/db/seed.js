// Idempotent development seed: 1 admin, 1 approved volunteer, 1 unapproved volunteer,
// 2 citizens, 2 sample reports, 15 Sylhet facilities, and 3 disaster announcements.
// Re-running updates accounts/facilities/announcements in place without duplicating rows.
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
  { key: 'pendingVolunteer', name: 'Karim Volunteer', email: 'pending.volunteer@disasterconnect.dev', phone: '+8801700000003', role: 'volunteer', is_approved: true, password: passwords.volunteer },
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

// 15 realistic facilities across Sylhet, Bangladesh (5 shelters, 5 hospitals, 5 relief centers).
const SYLHET_FACILITIES = [
  {
    id: '11111111-1111-4111-8111-111111110001',
    name: 'Sylhet Govt. Pilot High School Shelter',
    type: 'shelter',
    lat: 24.8924,
    lng: 91.8682,
    address: 'Kalighat Road, Bandar Bazar, Sylhet 3100',
    capacity: 450,
    phone: '+880821713410',
  },
  {
    id: '11111111-1111-4111-8111-111111110002',
    name: 'MC College Emergency Flood Shelter',
    type: 'shelter',
    lat: 24.8998,
    lng: 91.9016,
    address: 'Tilagarh, Sylhet 3100',
    capacity: 600,
    phone: '+880821760384',
  },
  {
    id: '11111111-1111-4111-8111-111111110003',
    name: 'SUST Central Auditorium Safe Shelter',
    type: 'shelter',
    lat: 24.9172,
    lng: 91.8319,
    address: 'Kumargaon, Sylhet 3114',
    capacity: 800,
    phone: '+880821713491',
  },
  {
    id: '11111111-1111-4111-8111-111111110004',
    name: 'Amberkhana Girls School & College Shelter',
    type: 'shelter',
    lat: 24.9045,
    lng: 91.8698,
    address: 'Amberkhana Point, Airport Road, Sylhet 3100',
    capacity: 350,
    phone: '+880821714220',
  },
  {
    id: '11111111-1111-4111-8111-111111110005',
    name: 'South Surma Community Flood Center',
    type: 'shelter',
    lat: 24.8768,
    lng: 91.8669,
    address: 'Kadamtali, South Surma, Sylhet 3100',
    capacity: 400,
    phone: '+880821720512',
  },
  {
    id: '11111111-1111-4111-8111-111111110006',
    name: 'Sylhet MAG Osmani Medical College Hospital',
    type: 'hospital',
    lat: 24.9006,
    lng: 91.8535,
    address: 'Medical College Road, Kajolshah, Sylhet 3100',
    capacity: 900,
    phone: '+880821713667',
  },
  {
    id: '11111111-1111-4111-8111-111111110007',
    name: 'Jalalabad Ragib-Rabeya Medical College Hospital',
    type: 'hospital',
    lat: 24.9102,
    lng: 91.8529,
    address: 'Pathantula, Sylhet 3100',
    capacity: 550,
    phone: '+880821719090',
  },
  {
    id: '11111111-1111-4111-8111-111111110008',
    name: 'Sylhet Womens Medical College Hospital',
    type: 'hospital',
    lat: 24.8962,
    lng: 91.8744,
    address: 'Mirboxtula, Sylhet 3100',
    capacity: 400,
    phone: '+880821728444',
  },
  {
    id: '11111111-1111-4111-8111-111111110009',
    name: 'North East Medical College Hospital',
    type: 'hospital',
    lat: 24.8634,
    lng: 91.8726,
    address: 'Goharpur Road, South Surma, Sylhet 3100',
    capacity: 500,
    phone: '+880821728881',
  },
  {
    id: '11111111-1111-4111-8111-111111110010',
    name: 'Al Haramain Hospital Sylhet',
    type: 'hospital',
    lat: 24.8944,
    lng: 91.8772,
    address: 'Samato-30, Subhani Ghat, Sylhet 3100',
    capacity: 250,
    phone: '+880821729990',
  },
  {
    id: '11111111-1111-4111-8111-111111110011',
    name: 'Sylhet Red Crescent Emergency Relief Hub',
    type: 'relief_center',
    lat: 24.8969,
    lng: 91.8691,
    address: 'Chowhatta, Sylhet 3100',
    capacity: 300,
    phone: '+880821716540',
  },
  {
    id: '11111111-1111-4111-8111-111111110012',
    name: 'Zindabazar District Relief Distribution Center',
    type: 'relief_center',
    lat: 24.8949,
    lng: 91.8687,
    address: 'Zindabazar Point, Sylhet 3100',
    capacity: 250,
    phone: '+880821714111',
  },
  {
    id: '11111111-1111-4111-8111-111111110013',
    name: 'Shahjalal Upashahar Relief Depot',
    type: 'relief_center',
    lat: 24.8878,
    lng: 91.8842,
    address: 'Block B, Shahjalal Upashahar, Sylhet 3100',
    capacity: 350,
    phone: '+880821724321',
  },
  {
    id: '11111111-1111-4111-8111-111111110014',
    name: 'Shibganj Water & Food Aid Station',
    type: 'relief_center',
    lat: 24.8965,
    lng: 91.8904,
    address: 'Shibganj Bazar, Sylhet 3100',
    capacity: 200,
    phone: '+880821761290',
  },
  {
    id: '11111111-1111-4111-8111-111111110015',
    name: 'Subidbazar Volunteer Supply Center',
    type: 'relief_center',
    lat: 24.9061,
    lng: 91.8588,
    address: 'Subidbazar Main Road, Sylhet 3100',
    capacity: 220,
    phone: '+880821718765',
  },
];

const ANNOUNCEMENTS = [
  {
    id: '22222222-2222-4222-8222-222222220001',
    title: 'Surma River Flood Warning — Low-Lying Areas',
    body: 'Water levels in the Surma River are rising near Kanishail and South Surma. Residents in low-lying wards should prepare emergency kits and move valuables to higher ground.',
    severity: 'warning',
    is_published: true,
  },
  {
    id: '22222222-2222-4222-8222-222222220002',
    title: 'Critical: Emergency Shelters Open in Sylhet City',
    body: 'Five designated emergency shelters including Sylhet Govt. Pilot High School and SUST Central Auditorium are now open with clean drinking water and first-aid support.',
    severity: 'critical',
    is_published: true,
  },
  {
    id: '22222222-2222-4222-8222-222222220003',
    title: 'Relief Distribution Schedule & Offline Reporting Guide',
    body: 'Dry food and water purification packets are available from 9:00 AM to 6:00 PM at Chowhatta Red Crescent Hub and Shahjalal Upashahar Relief Depot. DisasterConnect saves reports offline if mobile data drops.',
    severity: 'info',
    is_published: true,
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
      if (!rows[0]) continue;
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
          `INSERT INTO assignments (report_id, volunteer_id)
           VALUES ($1, $2)
           ON CONFLICT (report_id) DO NOTHING`,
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

    for (const f of SYLHET_FACILITIES) {
      await client.query(
        `INSERT INTO facilities (id, name, type, location, address, capacity, phone, is_active)
         VALUES ($1, $2, $3, ST_SetSRID(ST_MakePoint($4, $5), 4326)::geography, $6, $7, $8, TRUE)
         ON CONFLICT (id) DO UPDATE
           SET name = EXCLUDED.name, type = EXCLUDED.type, location = EXCLUDED.location,
               address = EXCLUDED.address, capacity = EXCLUDED.capacity, phone = EXCLUDED.phone,
               is_active = TRUE`,
        [f.id, f.name, f.type, f.lng, f.lat, f.address, f.capacity, f.phone],
      );
    }
    logger.info(`Seeded ${SYLHET_FACILITIES.length} Sylhet facilities`);

    for (const a of ANNOUNCEMENTS) {
      await client.query(
        `INSERT INTO announcements (id, title, body, severity, created_by, is_published, published_at)
         VALUES ($1, $2, $3, $4, $5, $6, CASE WHEN $6::boolean THEN NOW() ELSE NULL END)
         ON CONFLICT (id) DO UPDATE
           SET title = EXCLUDED.title, body = EXCLUDED.body, severity = EXCLUDED.severity,
               is_published = EXCLUDED.is_published,
               published_at = COALESCE(announcements.published_at, EXCLUDED.published_at)`,
        [a.id, a.title, a.body, a.severity, ids.admin, a.is_published],
      );
    }
    logger.info(`Seeded ${ANNOUNCEMENTS.length} disaster announcements`);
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
