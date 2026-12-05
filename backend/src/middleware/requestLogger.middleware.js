const logger = require('../config/logger');

/** Logs method, path, status and duration for every request (no bodies, no tokens). */
function requestLogger(req, res, next) {
  const start = process.hrtime.bigint();
  res.on('finish', () => {
    const ms = Number(process.hrtime.bigint() - start) / 1e6;
    const level = res.statusCode >= 500 ? 'error' : res.statusCode >= 400 ? 'warn' : 'info';
    logger.log(level, `${req.method} ${req.originalUrl} ${res.statusCode} ${ms.toFixed(1)}ms`, {
      ip: req.ip,
      userId: req.user?.id,
    });
  });
  next();
}

module.exports = requestLogger;
