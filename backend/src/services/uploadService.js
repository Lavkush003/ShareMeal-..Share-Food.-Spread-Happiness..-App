'use strict';

const env = require('../config/env');
const { storageProvider } = require('../storage');
const { validateImage } = require('../utils/imageValidation');
const ApiError = require('../utils/ApiError');

async function uploadImage(file) {
  if (!file?.buffer) throw ApiError.badRequest('Image file is required');

  const { mimeType, extension } = validateImage(file, env.storage.maxBytes);
  const saved = await storageProvider().save(file.buffer, { extension, mimeType });

  return {
    storageKey: saved.storageKey,
    url: saved.url ?? null,
    mimeType,
    size: file.size ?? file.buffer.length,
    originalName: file.originalname
  };
}

async function getSignedUrl(storageKey) {
  const key = typeof storageKey === 'string' ? storageKey.trim() : '';
  if (!key) throw ApiError.badRequest('storageKey is required');

  const url = await storageProvider().signedReadUrl(key);
  if (!url) throw ApiError.unavailable('A signed URL is not available for this storage provider');

  return { storageKey: key, url, signedUrl: url };
}

module.exports = { uploadImage, getSignedUrl };
