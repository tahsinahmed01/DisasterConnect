const fs = require('fs');
const path = require('path');
const env = require('./env');
const logger = require('./logger');

let initialized = false;
let messagingInstance = null;

function resolveServiceAccountPath(configuredPath) {
  if (!configuredPath) return null;
  if (path.isAbsolute(configuredPath)) return configuredPath;
  return path.resolve(__dirname, '../..', configuredPath);
}

function initFirebase() {
  if (initialized) return messagingInstance;
  initialized = true;

  const rawPath = (process.env.FIREBASE_SERVICE_ACCOUNT_PATH ?? env.FIREBASE_SERVICE_ACCOUNT_PATH ?? '').trim();
  if (!rawPath) {
    logger.warn('FIREBASE_SERVICE_ACCOUNT_PATH is not set; push notifications will be skipped.');
    return null;
  }

  const resolvedPath = resolveServiceAccountPath(rawPath);
  if (!resolvedPath || !fs.existsSync(resolvedPath)) {
    logger.warn(`Firebase service account file not found at "${resolvedPath}"; push notifications will be skipped.`);
    return null;
  }

  try {
    const admin = require('firebase-admin');
    const rawJson = fs.readFileSync(resolvedPath, 'utf8');
    const serviceAccount = JSON.parse(rawJson);

    if (!admin.apps.length) {
      admin.initializeApp({
        credential: admin.credential.cert(serviceAccount),
      });
    }

    messagingInstance = admin.messaging();
    logger.info('Firebase Admin SDK initialized for push notifications.');
    return messagingInstance;
  } catch (err) {
    logger.warn(`Failed to initialize Firebase Admin SDK (${err.message}); push notifications will be skipped.`);
    messagingInstance = null;
    return null;
  }
}

function getMessaging() {
  return initFirebase();
}

function isFirebaseEnabled() {
  return getMessaging() !== null;
}

function _resetFirebaseForTests() {
  initialized = false;
  messagingInstance = null;
}

module.exports = {
  getMessaging,
  isFirebaseEnabled,
  _resetFirebaseForTests,
};
