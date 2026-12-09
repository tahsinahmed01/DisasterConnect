const fs = require('fs');
const path = require('path');
const express = require('express');
const helmet = require('helmet');
const cors = require('cors');
const yaml = require('js-yaml');
const swaggerUi = require('swagger-ui-express');
const env = require('./config/env');
const db = require('./db/pool');
const requestLogger = require('./middleware/requestLogger.middleware');
const { globalLimiter, authLimiter } = require('./middleware/rateLimit.middleware');
const { notFoundHandler, errorHandler } = require('./middleware/error.middleware');
const { UPLOAD_DIR } = require('./middleware/upload.middleware');
const authRoutes = require('./modules/auth/auth.routes');
const usersRoutes = require('./modules/users/users.routes');
const reportsRoutes = require('./modules/reports/reports.routes');
const facilitiesRoutes = require('./modules/facilities/facilities.routes');
const announcementsRoutes = require('./modules/announcements/announcements.routes');
const adminRoutes = require('./modules/admin/admin.routes');
const syncRoutes = require('./modules/sync/sync.routes');

const app = express();

app.disable('x-powered-by');
app.use(helmet());
app.use(
  cors({
    origin: env.CORS_ORIGIN === '*' ? '*' : env.CORS_ORIGIN.split(',').map((o) => o.trim()),
  }),
);
app.use(requestLogger);
app.use(globalLimiter);
app.use(express.json({ limit: '100kb' }));

app.get('/health', async (req, res) => {
  try {
    await db.query('SELECT 1');
    res.json({ status: 'ok', database: 'ok' });
  } catch {
    res.status(503).json({ error: { code: 'SERVICE_UNAVAILABLE', message: 'Database is unavailable' } });
  }
});

const openApiSpecPath = [
  path.resolve(__dirname, '../../api/openapi.yaml'),
  path.resolve(__dirname, '../openapi.yaml'),
].find((candidate) => fs.existsSync(candidate));

if (openApiSpecPath) {
  const openApiSpec = yaml.load(fs.readFileSync(openApiSpecPath, 'utf8'));
  app.get('/docs.json', (req, res) => {
    res.json(openApiSpec);
  });
  app.use(
    '/docs',
    (req, res, next) => {
      res.removeHeader('Content-Security-Policy');
      next();
    },
    swaggerUi.serve,
    swaggerUi.setup(openApiSpec, { customSiteTitle: 'DisasterConnect API Docs' }),
  );
}

// Uploaded images: server-generated names only, no directory listing, no dotfiles,
// nosniff and a locked-down CSP so a file can never execute as a page.
app.use(
  '/uploads',
  express.static(UPLOAD_DIR, {
    index: false,
    dotfiles: 'deny',
    fallthrough: true,
    acceptRanges: true,
    maxAge: '7d',
    setHeaders: (res) => {
      res.setHeader('Accept-Ranges', 'bytes');
      res.setHeader('X-Content-Type-Options', 'nosniff');
      res.setHeader('Content-Security-Policy', "default-src 'none'");
      res.setHeader('Cross-Origin-Resource-Policy', 'cross-origin');
    },
  }),
);

app.use('/auth', authLimiter, authRoutes);
app.use('/users', usersRoutes);
app.use('/reports', reportsRoutes);
app.use('/facilities', facilitiesRoutes);
app.use('/announcements', announcementsRoutes);
app.use('/admin', adminRoutes);
app.use('/sync', syncRoutes);

app.use(notFoundHandler);
app.use(errorHandler);

module.exports = app;
