const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const multer = require('multer');
const env = require('../config/env');
const AppError = require('../utils/AppError');

const UPLOAD_DIR = path.resolve(env.UPLOAD_DIR);
fs.mkdirSync(UPLOAD_DIR, { recursive: true });

const MAX_FILES = 5;
const MAX_IMAGE_SIZE = 10 * 1024 * 1024; // 10 MB per photo
const MAX_VIDEO_SIZE = 100 * 1024 * 1024; // 100 MB per video

const IMAGE_EXTENSIONS = {
  'image/jpeg': '.jpg',
  'image/png': '.png',
  'image/webp': '.webp',
};

const VIDEO_EXTENSIONS = {
  'video/mp4': '.mp4',
  'video/quicktime': '.mov',
  'video/webm': '.webm',
};

const EXTENSIONS = { ...IMAGE_EXTENSIONS, ...VIDEO_EXTENSIONS };

function getMediaType(mimetype) {
  return VIDEO_EXTENSIONS[mimetype] ? 'video' : 'image';
}

// Server-generated names only: the client's original filename is never used on disk.
const storage = multer.diskStorage({
  destination: UPLOAD_DIR,
  filename: (req, file, cb) => cb(null, `${crypto.randomUUID()}${EXTENSIONS[file.mimetype] || ''}`),
});

const uploadReportImages = multer({
  storage,
  limits: { fileSize: MAX_VIDEO_SIZE, files: MAX_FILES, fields: 5, parts: MAX_FILES + 5 },
  fileFilter: (req, file, cb) => {
    if (!EXTENSIONS[file.mimetype]) {
      return cb(
        new AppError(
          415,
          'UNSUPPORTED_MEDIA_TYPE',
          'Only JPEG, PNG, WebP images and MP4, MOV, WebM videos are allowed',
        ),
      );
    }
    return cb(null, true);
  },
}).array('images', MAX_FILES);

/** Enforces the 10 MB per-photo limit cleanly even though Multer's outer cap is 100 MB for videos. */
function validateMediaSizes(files = []) {
  for (const file of files) {
    if (getMediaType(file.mimetype) === 'image' && file.size > MAX_IMAGE_SIZE) {
      throw new AppError(413, 'PAYLOAD_TOO_LARGE', 'Each photo must be 10 MB or smaller');
    }
    if (getMediaType(file.mimetype) === 'video' && file.size > MAX_VIDEO_SIZE) {
      throw new AppError(413, 'PAYLOAD_TOO_LARGE', 'Each video must be 100 MB or smaller');
    }
  }
}

/** Checks magic bytes so renamed non-media files cannot pass as images or videos. */
function hasMediaSignature(filePath, mimetype) {
  const fd = fs.openSync(filePath, 'r');
  const buf = Buffer.alloc(12);
  let bytesRead = 0;
  try {
    bytesRead = fs.readSync(fd, buf, 0, 12, 0);
  } finally {
    fs.closeSync(fd);
  }
  if (bytesRead < 4) return false;

  switch (mimetype) {
    case 'image/jpeg':
      return bytesRead >= 3 && buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff;
    case 'image/png':
      return (
        bytesRead >= 8 &&
        buf.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))
      );
    case 'image/webp':
      return (
        bytesRead >= 12 &&
        buf.toString('ascii', 0, 4) === 'RIFF' &&
        buf.toString('ascii', 8, 12) === 'WEBP'
      );
    case 'video/mp4':
      return bytesRead >= 8 && buf.toString('ascii', 4, 8) === 'ftyp';
    case 'video/quicktime':
      return (
        bytesRead >= 8 &&
        ['ftyp', 'moov', 'mdat', 'wide', 'free'].includes(buf.toString('ascii', 4, 8))
      );
    case 'video/webm':
      return buf[0] === 0x1a && buf[1] === 0x45 && buf[2] === 0xdf && buf[3] === 0xa3;
    default:
      return false;
  }
}

function removeFiles(files = []) {
  for (const file of files) fs.rm(file.path, { force: true }, () => {});
}

module.exports = {
  UPLOAD_DIR,
  MAX_FILES,
  MAX_IMAGE_SIZE,
  MAX_VIDEO_SIZE,
  getMediaType,
  validateMediaSizes,
  uploadReportImages,
  hasMediaSignature,
  hasImageSignature: hasMediaSignature,
  removeFiles,
};
