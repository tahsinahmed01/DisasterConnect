const multer = require('multer');
const logger = require('../config/logger');
const AppError = require('../utils/AppError');

function notFoundHandler(req, res, next) {
  next(AppError.notFound(`Route ${req.method} ${req.path} not found`));
}

// Maps known library errors to AppError so every response uses the standard envelope.
function normalizeError(err) {
  if (err instanceof AppError) return err;

  if (err instanceof multer.MulterError) {
    switch (err.code) {
      case 'LIMIT_FILE_SIZE':
        return new AppError(
          413,
          'PAYLOAD_TOO_LARGE',
          'File exceeds size limit (photos <= 10 MB, videos <= 100 MB)',
        );
      case 'LIMIT_FILE_COUNT':
        return new AppError(400, 'TOO_MANY_FILES', 'A maximum of 5 media files can be uploaded per request');
      case 'LIMIT_UNEXPECTED_FILE':
        return new AppError(400, 'UNEXPECTED_FIELD', 'Images must be sent in the "images" form field');
      default:
        return new AppError(400, 'UPLOAD_ERROR', err.message);
    }
  }

  // body-parser errors
  if (err.type === 'entity.parse.failed') return new AppError(400, 'INVALID_JSON', 'Request body is not valid JSON');
  if (err.type === 'entity.too.large') return new AppError(413, 'PAYLOAD_TOO_LARGE', 'Request body is too large');

  // PostgreSQL errors that can leak through
  if (err.code === '23505') return new AppError(409, 'CONFLICT', 'Resource already exists');
  if (err.code === '22P02') return new AppError(400, 'VALIDATION_ERROR', 'Invalid input syntax');
  if (err.code === 'ECONNREFUSED' || err.code === '57P01') {
    return new AppError(503, 'SERVICE_UNAVAILABLE', 'Database is unavailable');
  }

  return null;
}

// eslint-disable-next-line no-unused-vars
function errorHandler(err, req, res, next) {
  const appErr = normalizeError(err);
  if (!appErr) {
    logger.error('Unhandled error', { method: req.method, path: req.originalUrl, stack: err.stack });
    return res.status(500).json({ error: { code: 'INTERNAL_ERROR', message: 'An unexpected error occurred' } });
  }
  if (appErr.status >= 500) logger.error(appErr.message, { code: appErr.code, path: req.originalUrl });
  return res.status(appErr.status).json({ error: { code: appErr.code, message: appErr.message } });
}

module.exports = { notFoundHandler, errorHandler };
