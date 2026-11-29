'use strict';

const crypto = require('node:crypto');
const IdempotencyRecord = require('../models/IdempotencyRecord');
const { sha256 } = require('../services/tokenService');
const ApiError = require('../utils/ApiError');

const TTL_MS = 24 * 60 * 60 * 1000;

function requestHash(req) {
  return crypto
    .createHash('sha256')
    .update(JSON.stringify({ body: req.body ?? null, query: req.query ?? null }))
    .digest('hex');
}

function idempotency(req, res, next) {
  const key = req.headers['idempotency-key'];
  if (!key || !req.auth?.userId) return next();
  if (String(key).length > 200) return next(ApiError.badRequest('Idempotency key is too long'));

  const hash = requestHash(req);

  (async () => {
    const existing = await IdempotencyRecord.findOne({ userId: req.auth.userId, key });
    if (existing) {
      if (existing.requestHash !== hash) {
        throw ApiError.conflict('Idempotency key was used with a different payload');
      }
      return res.status(existing.responseStatus).json(existing.responseBody);
    }

    const originalJson = res.json.bind(res);
    res.json = (body) => {
      originalJson(body);
      IdempotencyRecord.create({
        key,
        userId: req.auth.userId,
        method: req.method,
        path: req.originalUrl,
        requestHash: hash,
        responseStatus: res.statusCode,
        responseBody: body,
        expiresAt: new Date(Date.now() + TTL_MS)
      }).catch(() => {});
      return res;
    };
    return next();
  })().catch(next);
}

module.exports = { idempotency, sha256 };
