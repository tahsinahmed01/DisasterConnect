// Resets and populates demo data for live DisasterConnect presentations:
// 1. Applies pending migrations (`migrate.js`)
// 2. Seeds demo accounts, 15 Sylhet facilities, and 3 announcements (`seed.js`)
// 3. Idempotently seeds 25 realistic Sylhet emergency reports across all categories,
//    all statuses, realistic multi-step status histories, and volunteer assignments.
const { execFileSync } = require('node:child_process');
const path = require('node:path');
const logger = require('../config/logger');
const { pool, withTransaction } = require('./pool');

const DEMO_REPORTS = [
  { n: 1, owner: 'citizen1', category: 'flood', status: 'submitted', lat: 24.8949, lng: 91.8687, daysAgo: 0, priority: 84, flagged: false, desc: 'Sudden flash flood submerged lower ground shops near Zindabazar main intersection; waist-deep water.' },
  { n: 2, owner: 'citizen2', category: 'medical', status: 'submitted', lat: 24.9045, lng: 91.8698, daysAgo: 0, priority: 95, flagged: false, desc: 'Elderly stroke patient unable to reach Osmani Hospital due to blocked Amberkhana feeder lane.' },
  { n: 3, owner: 'citizen1', category: 'fire', status: 'submitted', lat: 24.8998, lng: 91.9016, daysAgo: 1, priority: 92, flagged: false, desc: 'Transformer sparked electrical fire outside residential apartment building in Tilagarh.' },
  { n: 4, owner: 'citizen2', category: 'road_blockage', status: 'submitted', lat: 24.9172, lng: 91.8319, daysAgo: 1, priority: 64, flagged: false, desc: 'Landslide debris and fallen electric pole blocking SUST Kumargaon approach road.' },
  { n: 5, owner: 'citizen1', category: 'missing_person', status: 'submitted', lat: 24.8768, lng: 91.8669, daysAgo: 2, priority: 78, flagged: false, desc: '10-year-old child separated from family near South Surma Kadamtali bus stand evacuation.' },

  { n: 6, owner: 'citizen2', category: 'flood', status: 'under_review', lat: 24.8891, lng: 91.8794, daysAgo: 2, priority: 86, flagged: false, desc: 'Surma river embankment seepage flooding ground-floor clinics in Mendibag area.' },
  { n: 7, owner: 'citizen1', category: 'medical', status: 'under_review', lat: 24.8965, lng: 91.8552, daysAgo: 3, priority: 97, flagged: false, override: true, desc: 'Pregnant mother experiencing complications trapped in flooded compound at Bagbari.' },
  { n: 8, owner: 'citizen2', category: 'fire', status: 'under_review', lat: 24.8902, lng: 91.8618, daysAgo: 3, priority: 90, flagged: false, desc: 'Gas cylinder leak ignited kitchen fire in tin-shed market stall at Bondor Bazar.' },
  { n: 9, owner: 'citizen1', category: 'other', status: 'under_review', lat: 24.8842, lng: 91.8835, daysAgo: 4, priority: 52, flagged: false, desc: 'Clean drinking water contamination reported at Shahjalal Uposhohor Block D handpump.' },

  { n: 10, owner: 'citizen2', category: 'flood', status: 'assigned', lat: 24.9012, lng: 91.8495, daysAgo: 4, priority: 88, flagged: false, desc: 'Knee-deep water cutting off 18 households in Modina Market Ward 9 lane; seniors need boat pickup.' },
  { n: 11, owner: 'citizen1', category: 'medical', status: 'assigned', lat: 24.8975, lng: 91.8621, daysAgo: 5, priority: 94, flagged: false, desc: 'Insulin supply depleted for two diabetic patients marooned at Lamabazar alley.' },
  { n: 12, owner: 'citizen2', category: 'road_blockage', status: 'assigned', lat: 24.8938, lng: 91.8886, daysAgo: 5, priority: 68, flagged: false, desc: 'Banyan tree uprooted across Shibganj Senpara link road blocking ambulance route.' },
  { n: 13, owner: 'citizen1', category: 'missing_person', status: 'assigned', lat: 24.9083, lng: 91.8562, daysAgo: 6, priority: 80, flagged: false, desc: 'Elderly grandfather wearing white panjabi last seen near Subid Bazar mosque at 11 AM.' },

  { n: 14, owner: 'citizen2', category: 'flood', status: 'in_progress', lat: 24.8825, lng: 91.8748, daysAgo: 6, priority: 85, flagged: false, desc: 'Rescue boat team dispatched to evacuate 12 residents from Uposhohor Sector 2.' },
  { n: 15, owner: 'citizen1', category: 'fire', status: 'in_progress', lat: 24.8958, lng: 91.8752, daysAgo: 7, priority: 91, flagged: false, desc: 'Warehouse short-circuit smoke contained at Mirabazar corner; cooling operations ongoing.' },
  { n: 16, owner: 'citizen2', category: 'medical', status: 'in_progress', lat: 24.9024, lng: 91.8655, daysAgo: 8, priority: 93, flagged: false, desc: 'Volunteer paramedics transporting injured motorcyclist from Kazitula bridge to Osmani ER.' },
  { n: 17, owner: 'citizen1', category: 'other', status: 'in_progress', lat: 24.9108, lng: 91.8441, daysAgo: 9, priority: 58, flagged: false, desc: 'Temporary shelter generator out of fuel at Akhalia primary school relief point.' },

  { n: 18, owner: 'citizen2', category: 'flood', status: 'resolved', lat: 24.8915, lng: 91.8712, daysAgo: 10, priority: 82, flagged: false, desc: 'Family of 5 safely evacuated by inflatable boat from Taltola low-lying lane.' },
  { n: 19, owner: 'citizen1', category: 'medical', status: 'resolved', lat: 24.8986, lng: 91.8644, daysAgo: 11, priority: 90, flagged: false, desc: 'First-aid kit and oral rehydration saline delivered to 30 shelter residents in Rickabibazar.' },
  { n: 20, owner: 'citizen2', category: 'road_blockage', status: 'resolved', lat: 24.9061, lng: 91.8819, daysAgo: 12, priority: 66, flagged: false, desc: 'Culvert washout temporarily bridged with sandbags along Majortila road.' },
  { n: 21, owner: 'citizen1', category: 'fire', status: 'resolved', lat: 24.8874, lng: 91.8576, daysAgo: 13, priority: 89, flagged: false, desc: 'Generator fire extinguished safely near Sheikhghat cold storage without casualties.' },

  { n: 22, owner: 'citizen2', category: 'other', status: 'rejected', lat: 24.9135, lng: 91.8255, daysAgo: 7, priority: 35, flagged: false, desc: 'Duplicate test submission from Tukerbazar market checkpoint.' },
  { n: 23, owner: 'citizen1', category: 'road_blockage', status: 'rejected', lat: 24.8951, lng: 91.8689, daysAgo: 9, priority: 40, flagged: false, desc: 'Road already cleared by city corporation prior to volunteer dispatch.' },

  { n: 24, owner: 'citizen2', category: 'flood', status: 'flagged', lat: 24.8950, lng: 91.8688, daysAgo: 0, priority: 83, flagged: true, note: 'Probable duplicate near Zindabazar intersection', desc: 'Heavy flooding reported around Zindabazar point blocking rickshaws and ground shops.' },
  { n: 25, owner: 'citizen1', category: 'missing_person', status: 'flagged', lat: 24.8769, lng: 91.8670, daysAgo: 2, priority: 77, flagged: true, note: 'Probable duplicate for South Surma bus stand alert', desc: 'Missing boy in blue t-shirt reported near Kadamtali bus terminal.' },
];

function buildTransitions(report, ids) {
  const baseMs = Date.now() - report.daysAgo * 24 * 60 * 60 * 1000 - (report.n % 6) * 3600 * 1000;
  const at = (minsAfter) => new Date(baseMs + minsAfter * 60 * 1000);
  const ownerId = ids[report.owner];
  const volId = ids.volunteer;
  const adminId = ids.admin;

  const list = [
    {
      oldStatus: null,
      newStatus: 'submitted',
      changedBy: ownerId,
      note: 'Submitted by citizen',
      at: at(0),
    },
  ];

  if (report.status === 'submitted') return { createdAt: at(0), updatedAt: at(0), transitions: list };

  if (report.status === 'flagged') {
    list.push({
      oldStatus: 'submitted',
      newStatus: 'flagged',
      changedBy: adminId,
      note: report.note || 'Probable duplicate',
      at: at(10),
    });
    return { createdAt: at(0), updatedAt: at(10), transitions: list };
  }

  if (report.status === 'rejected') {
    list.push({
      oldStatus: 'submitted',
      newStatus: 'rejected',
      changedBy: adminId,
      note: 'Marked invalid / already cleared',
      at: at(25),
    });
    return { createdAt: at(0), updatedAt: at(25), transitions: list };
  }

  list.push({
    oldStatus: 'submitted',
    newStatus: 'under_review',
    changedBy: adminId,
    note: 'Triaged by emergency control room',
    at: at(12),
  });
  if (report.status === 'under_review') return { createdAt: at(0), updatedAt: at(12), transitions: list };

  list.push({
    oldStatus: 'under_review',
    newStatus: 'assigned',
    changedBy: volId,
    note: 'Accepted by Rahim Volunteer',
    at: at(28),
  });
  if (report.status === 'assigned') return { createdAt: at(0), updatedAt: at(28), transitions: list };

  list.push({
    oldStatus: 'assigned',
    newStatus: 'in_progress',
    changedBy: volId,
    note: 'Responder en route / on scene',
    at: at(48),
  });
  if (report.status === 'in_progress') return { createdAt: at(0), updatedAt: at(48), transitions: list };

  list.push({
    oldStatus: 'in_progress',
    newStatus: 'resolved',
    changedBy: volId,
    note: 'Incident resolved and citizens assisted safely',
    at: at(95),
  });
  return { createdAt: at(0), updatedAt: at(95), transitions: list };
}

async function runDemoReset() {
  const nodeBin = process.execPath;
  execFileSync(nodeBin, [path.join(__dirname, 'migrate.js')], { stdio: 'inherit' });
  execFileSync(nodeBin, [path.join(__dirname, 'seed.js')], { stdio: 'inherit' });

  const userRows = await pool.query(
    `SELECT id, email FROM users WHERE email = ANY($1::text[])`,
    [[
      'admin@disasterconnect.dev',
      'volunteer@disasterconnect.dev',
      'citizen1@disasterconnect.dev',
      'citizen2@disasterconnect.dev',
    ]]
  );

  const emailToId = new Map(userRows.rows.map((r) => [r.email, r.id]));
  const ids = {
    admin: emailToId.get('admin@disasterconnect.dev'),
    volunteer: emailToId.get('volunteer@disasterconnect.dev'),
    citizen1: emailToId.get('citizen1@disasterconnect.dev'),
    citizen2: emailToId.get('citizen2@disasterconnect.dev'),
  };

  if (!ids.admin || !ids.volunteer || !ids.citizen1 || !ids.citizen2) {
    throw new Error('Required demo users were not found after running seed.js');
  }

  await withTransaction(async (client) => {
    await client.query(
      `DELETE FROM reports WHERE client_uuid::text LIKE 'dddd0000-0000-4000-8000-%'`
    );

    for (const report of DEMO_REPORTS) {
      const clientUuid = `dddd0000-0000-4000-8000-${String(report.n).padStart(12, '0')}`;
      const { createdAt, updatedAt, transitions } = buildTransitions(report, ids);
      const needsVolunteer = ['assigned', 'in_progress', 'resolved'].includes(report.status);
      const assignedVolunteerId = needsVolunteer ? ids.volunteer : null;

      const inserted = await client.query(
        `INSERT INTO reports (
           client_uuid, user_id, category, description, location,
           priority_score, status, is_flagged, assigned_volunteer_id,
           priority_overridden, created_at, updated_at
         )
         VALUES (
           $1::uuid, $2, $3, $4, ST_SetSRID(ST_MakePoint($5, $6), 4326)::geography,
           $7, $8, $9, $10, $11, $12, $13
         )
         RETURNING id`,
        [
          clientUuid,
          ids[report.owner],
          report.category,
          report.desc,
          report.lng,
          report.lat,
          report.priority,
          report.status,
          Boolean(report.flagged),
          assignedVolunteerId,
          Boolean(report.override),
          createdAt,
          updatedAt,
        ]
      );

      const reportId = inserted.rows[0].id;

      for (const step of transitions) {
        await client.query(
          `INSERT INTO report_status_history (
             report_id, changed_by, old_status, new_status, note, created_at
           )
           VALUES ($1, $2, $3, $4, $5, $6)`,
          [reportId, step.changedBy, step.oldStatus, step.newStatus, step.note, step.at]
        );
      }

      if (needsVolunteer) {
        const assignedTransition = transitions.find((t) => t.newStatus === 'assigned');
        await client.query(
          `INSERT INTO assignments (report_id, volunteer_id, accepted_at)
           VALUES ($1, $2, $3)
           ON CONFLICT (report_id) DO UPDATE SET
             volunteer_id = EXCLUDED.volunteer_id,
             accepted_at = EXCLUDED.accepted_at`,
          [reportId, ids.volunteer, assignedTransition ? assignedTransition.at : updatedAt]
        );
      }
    }
  });

  logger.info(`Demo reset complete: seeded ${DEMO_REPORTS.length} Sylhet reports with history & assignments.`);
}

runDemoReset()
  .then(() => pool.end())
  .catch(async (err) => {
    logger.error('Demo reset failed:', err);
    await pool.end();
    process.exit(1);
  });
