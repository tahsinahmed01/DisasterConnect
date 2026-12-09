const { Router } = require('express');
const validate = require('../../middleware/validate.middleware');
const { authenticate } = require('../../middleware/auth.middleware');
const { requireResponder } = require('../../middleware/role.middleware');
const {
  uploadReportImages,
  validateMediaSizes,
  hasMediaSignature,
  getMediaType,
  removeFiles,
} = require('../../middleware/upload.middleware');
const AppError = require('../../utils/AppError');
const {
  createReportBody,
  reportIdParams,
  paginationQuery,
  listResponderFeedQuery,
  updateStatusBody,
} = require('./reports.schemas');
const reportsService = require('./reports.service');

const router = Router();
router.use(authenticate);

router.get('/', requireResponder, validate({ query: listResponderFeedQuery }), async (req, res) => {
  res.json(await reportsService.listResponderFeed(req.validated.query));
});

router.post('/', validate({ body: createReportBody }), async (req, res) => {
  const { report, created } = await reportsService.createReport(req.user, req.body);
  res.status(created ? 201 : 200).json(report);
});

// Static paths must be registered before /:id.
router.get('/mine', validate({ query: paginationQuery }), async (req, res) => {
  res.json(await reportsService.listMine(req.user, req.validated.query));
});

router.get('/assigned', requireResponder, validate({ query: paginationQuery }), async (req, res) => {
  res.json(await reportsService.listAssigned(req.user, req.validated.query));
});

router.get('/:id', validate({ params: reportIdParams }), async (req, res) => {
  res.json(await reportsService.getReportDetail(req.user, req.validated.params.id));
});

router.post('/:id/accept', requireResponder, validate({ params: reportIdParams }), async (req, res) => {
  res.json(await reportsService.acceptReport(req.user, req.validated.params.id));
});

router.patch(
  '/:id/status',
  requireResponder,
  validate({ params: reportIdParams, body: updateStatusBody }),
  async (req, res) => {
    const updated = await reportsService.updateReportStatus(
      req.user,
      req.validated.params.id,
      req.validated.body,
    );
    res.json(updated);
  },
);

router.post(
  '/:id/images',
  validate({ params: reportIdParams }),
  async (req, res, next) => {
    await reportsService.assertCanUploadImages(req.user, req.validated.params.id);
    next();
  },
  uploadReportImages,
  async (req, res) => {
    const files = req.files || [];
    if (files.length === 0) {
      throw AppError.badRequest('Attach at least one photo or video in the "images" field', 'NO_FILES');
    }
    try {
      validateMediaSizes(files);
      if (!files.every((f) => hasMediaSignature(f.path, f.mimetype))) {
        throw new AppError(
          415,
          'UNSUPPORTED_MEDIA_TYPE',
          'File content does not match a valid image or video format',
        );
      }
      const images = await reportsService.addImages(
        req.validated.params.id,
        files.map((f) => ({ filename: f.filename, mediaType: getMediaType(f.mimetype) })),
      );
      res.status(201).json({
        images,
        media: images.map((img) => ({ url: img.url, media_type: img.media_type || 'image' })),
      });
    } catch (err) {
      removeFiles(files);
      throw err;
    }
  },
);

module.exports = router;
