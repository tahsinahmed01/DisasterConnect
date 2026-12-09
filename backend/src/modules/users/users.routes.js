const { Router } = require('express');
const { z } = require('zod');
const db = require('../../db/pool');
const validate = require('../../middleware/validate.middleware');
const { authenticate } = require('../../middleware/auth.middleware');
const { name, phone } = require('../auth/auth.schemas');
const { USER_COLUMNS } = require('../auth/auth.service');

const router = Router();

const updateMeBody = z
  .object({ name: name.optional(), phone: phone.optional() })
  .refine((body) => body.name !== undefined || body.phone !== undefined, {
    message: 'Provide at least one of: name, phone',
  });

const deviceTokenBody = z.object({
  fcm_token: z.string().trim().min(10).max(4096),
  platform: z.enum(['android', 'ios', 'web']).default('android'),
  device_id: z.string().trim().min(1).max(128).optional(),
});

router.use(authenticate);

router.get('/me', (req, res) => {
  res.json(req.user);
});

router.put('/me', validate({ body: updateMeBody }), async (req, res) => {
  const { name: newName, phone: newPhone } = req.body;
  // Only columns present in the body are changed; phone may be explicitly cleared with null.
  const { rows } = await db.query(
    `UPDATE users
     SET name  = COALESCE($2::varchar, name),
         phone = CASE WHEN $3::boolean THEN $4::varchar ELSE phone END
     WHERE id = $1
     RETURNING ${USER_COLUMNS}`,
    [req.user.id, newName ?? null, newPhone !== undefined, newPhone ?? null],
  );
  res.json(rows[0]);
});

router.post('/me/device-token', validate({ body: deviceTokenBody }), async (req, res) => {
  const { fcm_token: fcmToken, platform, device_id: deviceId } = req.validated.body;

  const saved = await db.withTransaction(async (client) => {
    if (deviceId) {
      await client.query(
        'DELETE FROM device_tokens WHERE user_id = $1 AND device_id = $2 AND fcm_token <> $3',
        [req.user.id, deviceId, fcmToken],
      );
    }

    const { rows } = await client.query(
      `INSERT INTO device_tokens (user_id, fcm_token, platform, device_id)
       VALUES ($1, $2, $3, $4)
       ON CONFLICT (fcm_token)
       DO UPDATE SET
         user_id    = EXCLUDED.user_id,
         platform   = EXCLUDED.platform,
         device_id  = COALESCE(EXCLUDED.device_id, device_tokens.device_id),
         updated_at = NOW()
       RETURNING id, user_id, fcm_token, platform, device_id, updated_at`,
      [req.user.id, fcmToken, platform, deviceId ?? null],
    );
    return rows[0];
  });

  res.json(saved);
});

module.exports = router;
