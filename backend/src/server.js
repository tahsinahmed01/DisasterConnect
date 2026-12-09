const http = require('http');
const env = require('./config/env');
const logger = require('./config/logger');
const app = require('./app');
const { pool } = require('./db/pool');
const { initSocketServer, closeSocketServer } = require('./services/socket.service');
const { startPriorityScheduler } = require('./modules/reports/priority');

const httpServer = http.createServer(app);
initSocketServer(httpServer);
const stopPriorityScheduler = startPriorityScheduler();

const server = httpServer.listen(env.PORT, () => {
  logger.info(`DisasterConnect API listening on port ${env.PORT} (${env.NODE_ENV})`);
});

function shutdown(signal) {
  logger.info(`${signal} received, shutting down`);
  stopPriorityScheduler();
  server.close(async () => {
    await closeSocketServer();
    await pool.end();
    process.exit(0);
  });
  setTimeout(() => process.exit(1), 10000).unref();
}

process.on('SIGTERM', () => shutdown('SIGTERM'));
process.on('SIGINT', () => shutdown('SIGINT'));
process.on('unhandledRejection', (reason) => logger.error('Unhandled promise rejection', { reason: String(reason) }));
