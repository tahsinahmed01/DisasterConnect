const { Router } = require('express');
const validate = require('../../middleware/validate.middleware');
const { listFacilitiesQuery, nearbyFacilitiesQuery } = require('./facilities.schemas');
const facilitiesService = require('./facilities.service');

const router = Router();

router.get('/', validate({ query: listFacilitiesQuery }), async (req, res) => {
  res.json(await facilitiesService.listFacilities(req.validated.query));
});

router.get('/nearby', validate({ query: nearbyFacilitiesQuery }), async (req, res) => {
  res.json(await facilitiesService.findNearby(req.validated.query));
});

module.exports = router;
