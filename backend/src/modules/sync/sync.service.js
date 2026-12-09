const db = require('../../db/pool');
const { findProbableDuplicate } = require('../reports/duplicate');
const { syncReportItemSchema } = require('./sync.schemas');
const notificationService = require('../../services/notification.service');

function formatZodIssues(issues) {
  return issues
    .map((issue) => (issue.path.length ? `${issue.path.join('.')}: ${issue.message}` : issue.message))
    .join('; ');
}

async function processSingleItem(user, rawItem) {
  const rawUuid =
    rawItem && typeof rawItem === 'object' && typeof rawItem.client_uuid === 'string'
      ? rawItem.client_uuid
      : null;

  const parsed = syncReportItemSchema.safeParse(rawItem);
  if (!parsed.success) {
    return {
      client_uuid: rawUuid,
      status: 'invalid',
      reason: formatZodIssues(parsed.error.issues),
    };
  }

  const { client_uuid: clientUuid, category, description, latitude, longitude } = parsed.data;

  try {
    return await db.withTransaction(async (client) => {
      const inserted = await client.query(
        `INSERT INTO reports (client_uuid, user_id, category, description, location)
         VALUES ($1, $2, $3, $4, ST_SetSRID(ST_MakePoint($5, $6), 4326)::geography)
         ON CONFLICT (client_uuid) DO NOTHING
         RETURNING id, status`,
        [clientUuid, user.id, category, description, longitude, latitude],
      );

      if (inserted.rows[0]) {
        const report = inserted.rows[0];
        await client.query(
          `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
           VALUES ($1, $2, NULL, $3, 'Report submitted')`,
          [report.id, user.id, report.status],
        );

        const duplicate = await findProbableDuplicate(client, {
          category,
          lat: latitude,
          lng: longitude,
          excludeReportId: report.id,
        });

        if (duplicate) {
          await client.query('UPDATE reports SET is_flagged = TRUE WHERE id = $1', [report.id]);
          await client.query(
            `INSERT INTO report_status_history (report_id, changed_by, old_status, new_status, note)
             VALUES ($1, NULL, $2, $2, 'Probable duplicate')`,
            [report.id, report.status],
          );
        }

        return {
          client_uuid: clientUuid,
          status: 'created',
          server_id: report.id,
          _notifyPayload: {
            id: report.id,
            user_id: user.id,
            category,
            description,
          },
        };
      }

      const existing = await client.query('SELECT id, user_id FROM reports WHERE client_uuid = $1', [clientUuid]);
      if (!existing.rows[0]) {
        return {
          client_uuid: clientUuid,
          status: 'invalid',
          reason: 'Could not verify existing report state',
        };
      }

      if (existing.rows[0].user_id !== user.id) {
        return {
          client_uuid: clientUuid,
          status: 'invalid',
          reason: 'client_uuid is already used by another user',
        };
      }

      return {
        client_uuid: clientUuid,
        status: 'already_exists',
        server_id: existing.rows[0].id,
      };
    });
  } catch (err) {
    return {
      client_uuid: clientUuid,
      status: 'invalid',
      reason: err.message || 'Failed to sync report',
    };
  }
}

async function syncReports(user, rawReports) {
  const results = [];
  for (const item of rawReports) {
    // Process sequentially, each in its own DB transaction so one bad item never aborts the batch
    // and duplicate detection sees earlier items in the same batch.
    const outcome = await processSingleItem(user, item);
    if (outcome._notifyPayload) {
      void notificationService.notifyNewReportToVolunteers(outcome._notifyPayload);
      delete outcome._notifyPayload;
    }
    results.push(outcome);
  }
  return { results };
}

module.exports = {
  syncReports,
};
