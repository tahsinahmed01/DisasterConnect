const { Router } = require('express');
const validate = require('../../middleware/validate.middleware');
const { authenticate } = require('../../middleware/auth.middleware');
const { requireRole } = require('../../middleware/role.middleware');
const adminService = require('./admin.service');
const facilitiesService = require('../facilities/facilities.service');
const announcementsService = require('../announcements/announcements.service');
const {
  uuidParams,
  listUsersQuery,
  updateUserBody,
  flagReportBody,
  updatePriorityBody,
} = require('./admin.schemas');
const {
  facilityIdParams,
  createFacilityBody,
  updateFacilityBody,
} = require('../facilities/facilities.schemas');
const {
  announcementIdParams,
  paginationQuery,
  createAnnouncementBody,
  updateAnnouncementBody,
  publishAnnouncementBody,
} = require('../announcements/announcements.schemas');

const router = Router();
router.use(authenticate, requireRole('admin'));

// Dashboard stats
router.get('/stats', async (req, res) => {
  res.json(await adminService.getStats());
});

// Users management
router.get('/users', validate({ query: listUsersQuery }), async (req, res) => {
  res.json(await adminService.listUsers(req.validated.query));
});

router.patch('/users/:id', validate({ params: uuidParams, body: updateUserBody }), async (req, res) => {
  res.json(await adminService.updateUser(req.validated.params.id, req.validated.body));
});

// Report moderation
router.post('/reports/:id/flag', validate({ params: uuidParams, body: flagReportBody }), async (req, res) => {
  res.json(await adminService.flagReport(req.user, req.validated.params.id, req.validated.body));
});

router.patch('/reports/:id/priority', validate({ params: uuidParams, body: updatePriorityBody }), async (req, res) => {
  res.json(await adminService.updateReportPriority(req.user, req.validated.params.id, req.validated.body));
});

// Facilities CRUD
router.post('/facilities', validate({ body: createFacilityBody }), async (req, res) => {
  res.status(201).json(await facilitiesService.createFacility(req.validated.body));
});

router.put('/facilities/:id', validate({ params: facilityIdParams, body: updateFacilityBody }), async (req, res) => {
  res.json(await facilitiesService.updateFacility(req.validated.params.id, req.validated.body));
});

router.delete('/facilities/:id', validate({ params: facilityIdParams }), async (req, res) => {
  await facilitiesService.deleteFacility(req.validated.params.id);
  res.status(204).send();
});

// Announcements CRUD & publish toggle
router.get('/announcements', validate({ query: paginationQuery }), async (req, res) => {
  res.json(await announcementsService.listAll(req.validated.query));
});

router.post('/announcements', validate({ body: createAnnouncementBody }), async (req, res) => {
  res.status(201).json(await announcementsService.createAnnouncement(req.user, req.validated.body));
});

router.put('/announcements/:id', validate({ params: announcementIdParams, body: updateAnnouncementBody }), async (req, res) => {
  res.json(await announcementsService.updateAnnouncement(req.validated.params.id, req.validated.body));
});

router.patch('/announcements/:id/publish', validate({ params: announcementIdParams, body: publishAnnouncementBody }), async (req, res) => {
  res.json(await announcementsService.setPublished(req.validated.params.id, req.validated.body.is_published));
});

router.delete('/announcements/:id', validate({ params: announcementIdParams }), async (req, res) => {
  await announcementsService.deleteAnnouncement(req.validated.params.id);
  res.status(204).send();
});

module.exports = router;
