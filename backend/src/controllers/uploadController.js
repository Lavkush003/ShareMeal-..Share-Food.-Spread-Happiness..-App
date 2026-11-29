'use strict';

const uploadService = require('../services/uploadService');

async function uploadImage(req, res) {
  const result = await uploadService.uploadImage(req.file);
  return res.status(201).json(result);
}

async function getSignedUrl(req, res) {
  const result = await uploadService.getSignedUrl(req.params.storageKey);
  return res.status(200).json(result);
}

module.exports = { uploadImage, getSignedUrl };
