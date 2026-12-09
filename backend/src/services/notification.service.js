const db = require('../db/pool');
const logger = require('../config/logger');
const { getMessaging } = require('../config/firebase');

const INVALID_TOKEN_ERROR_CODES = new Set([
  'messaging/registration-token-not-registered',
  'messaging/invalid-registration-token',
]);

const FCM_BATCH_SIZE = 500;

function stringifyData(data = {}) {
  const out = {};
  for (const [key, value] of Object.entries(data)) {
    if (value !== undefined && value !== null) {
      out[key] = String(value);
    }
  }
  return out;
}

async function deleteStaleTokens(tokens) {
  if (!tokens.length) return 0;
  try {
    const { rowCount } = await db.query(
      'DELETE FROM device_tokens WHERE fcm_token = ANY($1::text[])',
      [tokens],
    );
    if (rowCount > 0) {
      logger.info(`Removed ${rowCount} unregistered FCM token(s) from device_tokens.`);
    }
    return rowCount;
  } catch (err) {
    logger.warn(`Failed to delete stale FCM tokens: ${err.message}`);
    return 0;
  }
}

async function sendToTokens(tokens, { title, body, data = {}, channelId = 'report_updates' }, messagingOverride = null) {
  const uniqueTokens = [...new Set((tokens || []).filter((t) => typeof t === 'string' && t.trim().length > 0))];
  if (!uniqueTokens.length) {
    return { skipped: false, sent: 0, failed: 0, removedTokens: 0 };
  }

  const messaging = messagingOverride || getMessaging();
  if (!messaging) {
    logger.info(`Skipping push notification "${title}" (${uniqueTokens.length} recipient token(s)): Firebase not configured.`);
    return { skipped: true, sent: 0, failed: 0, removedTokens: 0 };
  }

  let sent = 0;
  let failed = 0;
  const staleTokens = [];
  const stringData = stringifyData(data);

  for (let i = 0; i < uniqueTokens.length; i += FCM_BATCH_SIZE) {
    const batch = uniqueTokens.slice(i, i + FCM_BATCH_SIZE);
    try {
      const response = await messaging.sendEachForMulticast({
        tokens: batch,
        notification: { title, body },
        data: stringData,
        android: {
          priority: 'high',
          notification: {
            channelId,
          },
        },
      });

      sent += response.successCount || 0;
      failed += response.failureCount || 0;

      (response.responses || []).forEach((res, idx) => {
        if (!res.success && res.error && INVALID_TOKEN_ERROR_CODES.has(res.error.code)) {
          staleTokens.push(batch[idx]);
        }
      });
    } catch (err) {
      failed += batch.length;
      logger.warn(`FCM multicast send failed for "${title}": ${err.message}`);
    }
  }

  const removedTokens = await deleteStaleTokens(staleTokens);
  return { skipped: false, sent, failed, removedTokens };
}

async function notifyPublishedAnnouncement(announcement) {
  try {
    const { rows } = await db.query('SELECT DISTINCT fcm_token FROM device_tokens');
    const tokens = rows.map((r) => r.fcm_token);
    const snippet = (announcement.body || '').length > 160
      ? `${announcement.body.slice(0, 157)}...`
      : (announcement.body || '');

    return await sendToTokens(tokens, {
      title: `[${String(announcement.severity || 'info').toUpperCase()}] ${announcement.title}`,
      body: snippet,
      channelId: 'emergency_alerts',
      data: {
        type: 'announcement',
        announcement_id: announcement.id,
        severity: announcement.severity || 'info',
      },
    });
  } catch (err) {
    logger.warn(`notifyPublishedAnnouncement failed: ${err.message}`);
    return { skipped: false, sent: 0, failed: 0, removedTokens: 0 };
  }
}

async function notifyReportStatusChanged(report, { oldStatus, newStatus, note } = {}) {
  try {
    if (!report || !report.user_id) return { skipped: false, sent: 0, failed: 0, removedTokens: 0 };
    const { rows } = await db.query(
      'SELECT DISTINCT fcm_token FROM device_tokens WHERE user_id = $1',
      [report.user_id],
    );
    const tokens = rows.map((r) => r.fcm_token);
    const statusLabel = String(newStatus || report.status || '').replace(/_/g, ' ');
    const body = note
      ? `Your report is now "${statusLabel}": ${note}`
      : `Your ${report.category} report status changed to "${statusLabel}".`;

    return await sendToTokens(tokens, {
      title: 'Report Status Updated',
      body,
      channelId: 'report_updates',
      data: {
        type: 'report_status',
        report_id: report.id,
        old_status: oldStatus || '',
        new_status: newStatus || report.status || '',
      },
    });
  } catch (err) {
    logger.warn(`notifyReportStatusChanged failed: ${err.message}`);
    return { skipped: false, sent: 0, failed: 0, removedTokens: 0 };
  }
}

async function notifyNewReportToVolunteers(report) {
  try {
    if (!report || !report.id) return { skipped: false, sent: 0, failed: 0, removedTokens: 0 };
    const { rows } = await db.query(
      `SELECT DISTINCT dt.fcm_token
       FROM device_tokens dt
       INNER JOIN users u ON u.id = dt.user_id
       WHERE u.role = 'volunteer'
         AND u.is_approved = TRUE
         AND dt.user_id <> $1`,
      [report.user_id],
    );
    const tokens = rows.map((r) => r.fcm_token);
    const snippet = (report.description || '').length > 140
      ? `${report.description.slice(0, 137)}...`
      : (report.description || 'New emergency report submitted.');

    return await sendToTokens(tokens, {
      title: `New ${String(report.category || 'emergency').replace(/_/g, ' ')} report`,
      body: snippet,
      channelId: 'emergency_alerts',
      data: {
        type: 'new_report',
        report_id: report.id,
        category: report.category || 'other',
      },
    });
  } catch (err) {
    logger.warn(`notifyNewReportToVolunteers failed: ${err.message}`);
    return { skipped: false, sent: 0, failed: 0, removedTokens: 0 };
  }
}

module.exports = {
  sendToTokens,
  deleteStaleTokens,
  notifyPublishedAnnouncement,
  notifyReportStatusChanged,
  notifyNewReportToVolunteers,
};
