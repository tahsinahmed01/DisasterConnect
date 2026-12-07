const { Router } = require('express');
const validate = require('../../middleware/validate.middleware');
const { paginationQuery } = require('./announcements.schemas');
const announcementsService = require('./announcements.service');

const router = Router();

router.get('/', validate({ query: paginationQuery }), async (req, res) => {
  res.json(await announcementsService.listPublished(req.validated.query));
});

module.exports = router;
