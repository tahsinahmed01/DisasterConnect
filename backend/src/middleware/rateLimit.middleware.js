const rateLimit = require('express-rate-limit');
const env = require('../config/env');

const WINDOW_MS = 15 * 60 * 1000;

function createLimiter(limit, message) {
  return rateLimit({
    windowMs: WINDOW_MS,
    limit,
    standardHeaders: 'draft-7',
    legacyHeaders: false,
    handler: (req, res, next, options) =>
      res.status(options.statusCode).json({ error: { code: 'RATE_LIMITED', message } }),
  });
}

/** Applied to every request. */
const globalLimiter = createLimiter(env.RATE_LIMIT_MAX, 'Too many requests, please try again later');

/** Stricter limit for /auth/* to slow down credential stuffing. */
const authLimiter = createLimiter(
  env.AUTH_RATE_LIMIT_MAX,
  'Too many authentication attempts, please try again in 15 minutes',
);

module.exports = { globalLimiter, authLimiter };
