const bcrypt = require('bcrypt');
const env = require('../../config/env');
const db = require('../../db/pool');
const AppError = require('../../utils/AppError');
const {
  ACCESS_TOKEN_TTL_SECONDS,
  signAccessToken,
  generateRefreshToken,
  hashToken,
} = require('../../utils/tokens');

// Public user columns — password_hash is never selected for responses.
const USER_COLUMNS = 'id, name, email, phone, role, is_approved, created_at';

// Used to keep login timing similar whether or not the email exists.
const DUMMY_HASH = bcrypt.hashSync('dummy-password-for-timing', 10);

async function register({ name, email, phone, password, role }) {
  const passwordHash = await bcrypt.hash(password, env.BCRYPT_ROUNDS);
  // Volunteers and citizens are activated immediately upon registration.
  const isApproved = true;
  const { rows } = await db.query(
    `INSERT INTO users (name, email, phone, password_hash, role, is_approved)
     VALUES ($1, $2, $3, $4, $5, $6)
     ON CONFLICT (email) DO NOTHING
     RETURNING ${USER_COLUMNS}`,
    [name, email, phone ?? null, passwordHash, role, isApproved],
  );
  if (!rows[0]) throw AppError.conflict('An account with this email already exists', 'EMAIL_TAKEN');
  return rows[0];
}

async function issueTokens(client, user) {
  const refreshToken = generateRefreshToken();
  await client.query(
    `INSERT INTO refresh_tokens (user_id, token_hash, expires_at)
     VALUES ($1, $2, NOW() + make_interval(days => $3))`,
    [user.id, hashToken(refreshToken), env.REFRESH_TOKEN_TTL_DAYS],
  );
  return {
    access_token: signAccessToken(user),
    refresh_token: refreshToken,
    token_type: 'Bearer',
    expires_in: ACCESS_TOKEN_TTL_SECONDS,
    user,
  };
}

async function login({ email, password }) {
  const { rows } = await db.query(`SELECT ${USER_COLUMNS}, password_hash FROM users WHERE email = $1`, [email]);
  const row = rows[0];
  const valid = await bcrypt.compare(password, row ? row.password_hash : DUMMY_HASH);
  if (!row || !valid) throw AppError.unauthorized('Invalid email or password', 'INVALID_CREDENTIALS');

  const { password_hash: _omit, ...user } = row;
  return issueTokens(db.pool, user);
}

/** Rotates a refresh token: the old one is revoked and a new pair is issued atomically. */
async function refresh(refreshToken) {
  return db.withTransaction(async (client) => {
    const { rows } = await client.query(
      `SELECT rt.id AS token_id, rt.expires_at, rt.revoked_at, ${USER_COLUMNS.split(', ').map((c) => `u.${c}`).join(', ')}
       FROM refresh_tokens rt JOIN users u ON u.id = rt.user_id
       WHERE rt.token_hash = $1
       FOR UPDATE OF rt`,
      [hashToken(refreshToken)],
    );
    const row = rows[0];
    if (!row || row.revoked_at || row.expires_at <= new Date()) {
      throw AppError.unauthorized('Refresh token is invalid, expired or revoked', 'INVALID_REFRESH_TOKEN');
    }
    await client.query('UPDATE refresh_tokens SET revoked_at = NOW() WHERE id = $1', [row.token_id]);

    const { token_id: _id, expires_at: _exp, revoked_at: _rev, ...user } = row;
    return issueTokens(client, user);
  });
}

async function logout(refreshToken) {
  await db.query('UPDATE refresh_tokens SET revoked_at = NOW() WHERE token_hash = $1 AND revoked_at IS NULL', [
    hashToken(refreshToken),
  ]);
}

module.exports = { USER_COLUMNS, register, login, refresh, logout };
