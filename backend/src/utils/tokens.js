const crypto = require('node:crypto');
const jwt = require('jsonwebtoken');
const env = require('../config/env');

const JWT_ISSUER = 'disasterconnect';

/** Lifetime of access tokens in seconds (derived from ACCESS_TOKEN_TTL, e.g. "15m"). */
function accessTokenTtlSeconds() {
  const decoded = jwt.decode(jwt.sign({}, 'x', { expiresIn: env.ACCESS_TOKEN_TTL }));
  return decoded.exp - decoded.iat;
}
const ACCESS_TOKEN_TTL_SECONDS = accessTokenTtlSeconds();

function signAccessToken(user) {
  return jwt.sign({ role: user.role }, env.JWT_ACCESS_SECRET, {
    algorithm: 'HS256',
    subject: user.id,
    issuer: JWT_ISSUER,
    expiresIn: ACCESS_TOKEN_TTL_SECONDS,
  });
}

/** Opaque, high-entropy refresh token. Only its SHA-256 hash is stored. */
function generateRefreshToken() {
  return crypto.randomBytes(48).toString('base64url');
}

function hashToken(token) {
  return crypto.createHash('sha256').update(token).digest('hex');
}

module.exports = { JWT_ISSUER, ACCESS_TOKEN_TTL_SECONDS, signAccessToken, generateRefreshToken, hashToken };
