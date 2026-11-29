'use strict';

const path = require('node:path');
const ApiError = require('../utils/ApiError');

const ALLOWED = [
  { mime: 'image/jpeg', extensions: ['.jpg', '.jpeg'], matches: (b) => b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff },
  {
    mime: 'image/png',
    extensions: ['.png'],
    matches: (b) => b.length >= 8 && b.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))
  },
  {
    mime: 'image/webp',
    extensions: ['.webp'],
    matches: (b) => b.length >= 12 && b.subarray(0, 4).toString() === 'RIFF' && b.subarray(8, 12).toString() === 'WEBP'
  }
];

function validateImage(file, maxBytes) {
  if (!file?.buffer) throw ApiError.badRequest('Image file is required');
  if (file.size > maxBytes) throw ApiError.badRequest('Image exceeds maximum allowed size');

  const declared = ALLOWED.find((item) => item.mime === file.mimetype);
  if (!declared) throw ApiError.badRequest('Unsupported image MIME type');

  const extension = path.extname(file.originalname || '').toLowerCase();
  if (!declared.extensions.includes(extension)) {
    throw ApiError.badRequest('File extension does not match image MIME type');
  }
  if (!declared.matches(file.buffer)) {
    throw ApiError.badRequest('Image content validation failed');
  }

  return { mimeType: declared.mime, extension };
}

module.exports = { validateImage, ALLOWED_IMAGE_TYPES: ALLOWED.map((item) => item.mime) };
