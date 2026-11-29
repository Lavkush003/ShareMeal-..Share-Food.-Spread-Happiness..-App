'use strict';

const multer = require('multer');
const env = require('../config/env');
const ApiError = require('../utils/ApiError');
const { ALLOWED_IMAGE_TYPES } = require('../utils/imageValidation');

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: env.storage.maxBytes, files: 1 },
  fileFilter(_req, file, cb) {
    if (!ALLOWED_IMAGE_TYPES.includes(file.mimetype)) {
      return cb(ApiError.badRequest('Unsupported image MIME type'));
    }
    return cb(null, true);
  }
});

module.exports = { upload };
