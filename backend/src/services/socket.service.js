const { Server } = require('socket.io');
const jwt = require('jsonwebtoken');
const env = require('../config/env');
const db = require('../db/pool');
const logger = require('../config/logger');
const { JWT_ISSUER } = require('../utils/tokens');

let ioInstance = null;

function extractHandshakeToken(socket) {
  const authToken = socket.handshake.auth && socket.handshake.auth.token;
  if (typeof authToken === 'string' && authToken.trim()) {
    return authToken.trim().replace(/^Bearer\s+/i, '');
  }
  const header = socket.handshake.headers && socket.handshake.headers.authorization;
  if (typeof header === 'string' && header.startsWith('Bearer ')) {
    return header.slice(7).trim();
  }
  return null;
}

function initSocketServer(httpServer) {
  const origin = env.CORS_ORIGIN === '*'
    ? '*'
    : env.CORS_ORIGIN.split(',').map((o) => o.trim());

  const io = new Server(httpServer, {
    cors: {
      origin,
      methods: ['GET', 'POST'],
    },
  });

  io.use(async (socket, next) => {
    try {
      const token = extractHandshakeToken(socket);
      if (!token) {
        return next(new Error('UNAUTHORIZED'));
      }

      const payload = jwt.verify(token, env.JWT_ACCESS_SECRET, {
        algorithms: ['HS256'],
        issuer: JWT_ISSUER,
      });

      const { rows } = await db.query(
        'SELECT id, name, role, is_approved FROM users WHERE id = $1',
        [payload.sub],
      );
      if (!rows[0]) {
        return next(new Error('INVALID_TOKEN'));
      }

      socket.user = rows[0];
      return next();
    } catch {
      return next(new Error('UNAUTHORIZED'));
    }
  });

  io.on('connection', (socket) => {
    const user = socket.user;
    socket.join(`user:${user.id}`);

    if (user.role === 'admin') {
      socket.join('role:admin');
    } else if (user.role === 'volunteer') {
      if (user.is_approved) {
        socket.join('role:volunteer');
      }
    } else {
      socket.join('role:citizen');
    }

    logger.debug(`Socket connected: ${user.id} (${user.role})`);
  });

  ioInstance = io;
  return io;
}

function closeSocketServer() {
  if (!ioInstance) return Promise.resolve();
  return new Promise((resolve) => {
    ioInstance.close(() => {
      ioInstance = null;
      resolve();
    });
  });
}

function emitReportCreated(report) {
  if (!ioInstance || !report) return;
  ioInstance.to('role:volunteer').to('role:admin').emit('report:created', report);
}

function emitReportStatusChanged(report, meta = {}) {
  if (!ioInstance || !report) return;
  const payload = {
    ...report,
    old_status: meta.oldStatus ?? null,
    new_status: meta.newStatus ?? report.status,
    note: meta.note ?? null,
  };
  let target = ioInstance.to('role:volunteer').to('role:admin');
  if (report.user_id) {
    target = target.to(`user:${report.user_id}`);
  }
  target.emit('report:status_changed', payload);
}

module.exports = {
  initSocketServer,
  closeSocketServer,
  emitReportCreated,
  emitReportStatusChanged,
};
