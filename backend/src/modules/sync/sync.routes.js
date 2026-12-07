const { Router } = require('express');
const validate = require('../../middleware/validate.middleware');
const { authenticate } = require('../../middleware/auth.middleware');
const syncService = require('./sync.service');
const { syncReportsBody } = require('./sync.schemas');

const router = Router();

router.post('/reports', authenticate, validate({ body: syncReportsBody }), async (req, res) => {
  const payload = await syncService.syncReports(req.user, req.validated.body.reports);
  res.json(payload);
});

module.exports = router;
