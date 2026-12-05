const jwt = require('jsonwebtoken');
const env = require('../config/env');
const db = require('../db/pool');
const AppError = require('../utils/AppError');
const { JWT_ISSUER } = require('../utils/tokens');

/**
 * Verifies the `Authorization: Bearer <jwt>` header and loads the current user from the
 * database (so role/approval changes and deleted accounts take effect immediately).
 * Sets req.user = { id, name, email, phone, role, is_approved, created_at }.
 */
async function authenticate(req, res, next) {
  const header = req.get('authorization') || '';
  const [scheme, token] = header.split(' ');
  if (scheme !== 'Bearer' || !token) {
    return next(AppError.unauthorized('Missing or malformed Authorization header'));
  }

  let payload;
  try {
    payload = jwt.verify(token, env.JWT_ACCESS_SECRET, { algorithms: ['HS256'], issuer: JWT_ISSUER });
  } catch (err) {
    if (err.name === 'TokenExpiredError') return next(AppError.unauthorized('Access token has expired', 'TOKEN_EXPIRED'));
    return next(AppError.unauthorized('Access token is invalid', 'INVALID_TOKEN'));
  }

  const { rows } = await db.query(
    'SELECT id, name, email, phone, role, is_approved, created_at FROM users WHERE id = $1',
    [payload.sub],
  );
  if (!rows[0]) return next(AppError.unauthorized('User no longer exists', 'INVALID_TOKEN'));

  req.user = rows[0];
  return next();
}

module.exports = { authenticate };
