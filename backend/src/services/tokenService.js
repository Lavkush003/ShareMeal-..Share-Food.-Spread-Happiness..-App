'use strict';

const crypto = require('node:crypto');
const jwt = require('jsonwebtoken');
const env = require('../config/env');
const RefreshToken = require('../models/RefreshToken');
const ApiError = require('../utils/ApiError');

function sha256(value) {
  return crypto.createHash('sha256').update(value).digest('hex');
}

function issueAccessToken(user, profile) {
  return jwt.sign(
    {
      sub: user._id.toString(),
      role: user.role,
      accountStatus: user.accountStatus,
      verificationStatus: profile?.verificationStatus || null,
      tokenType: 'access'
    },
    env.jwtAccessSecret,
    { expiresIn: env.accessTokenTtl, jwtid: crypto.randomUUID() }
  );
}

async function issueRefreshToken(user, meta = {}, familyId = null) {
  const token = jwt.sign(
    { sub: user._id.toString(), tokenType: 'refresh' },
    env.jwtRefreshSecret,
    { expiresIn: env.refreshTokenTtl, jwtid: crypto.randomUUID() }
  );
  const decoded = jwt.decode(token);
  await RefreshToken.create({
    userId: user._id,
    tokenHash: sha256(token),
    familyId: familyId || crypto.randomUUID(),
    expiresAt: new Date(decoded.exp * 1000),
    userAgent: meta.userAgent || null,
    ip: meta.ip || null
  });
  return token;
}

async function revokeFamily(familyId) {
  if (!familyId) return;
  await RefreshToken.updateMany(
    { familyId, revokedAt: null },
    { $set: { revokedAt: new Date() } }
  );
}

function verifyAccessToken(token) {
  try {
    const payload = jwt.verify(token, env.jwtAccessSecret);
    if (payload.tokenType !== 'access') throw new Error('Wrong token type');
    return payload;
  } catch {
    throw ApiError.unauthorized('Invalid or expired access token');
  }
}

function verifyRefreshToken(token) {
  try {
    const payload = jwt.verify(token, env.jwtRefreshSecret);
    if (payload.tokenType !== 'refresh') throw new Error('Wrong token type');
    return payload;
  } catch {
    throw ApiError.unauthorized('Invalid or expired refresh token');
  }
}

async function rotateRefreshToken(token, meta = {}) {
  const payload = verifyRefreshToken(token);
  const now = new Date();
  const existing = await RefreshToken.findOne({ tokenHash: sha256(token) }).lean();
  if (!existing || existing.expiresAt.getTime() < now.getTime()) {
    throw ApiError.unauthorized('Refresh token is no longer valid');
  }
  if (existing.revokedAt || existing.replacedByHash) {
    await revokeFamily(existing.familyId);
    throw ApiError.unauthorized('Refresh token is no longer valid');
  }

  const claimed = await RefreshToken.findOneAndUpdate(
    {
      _id: existing._id,
      revokedAt: null,
      replacedByHash: null,
      expiresAt: { $gt: now }
    },
    { $set: { revokedAt: now } },
    { new: true }
  ).lean();
  if (!claimed) {
    await revokeFamily(existing.familyId);
    throw ApiError.unauthorized('Refresh token is no longer valid');
  }

  const user = await require('../models/User').findById(payload.sub);
  if (!user || user.accountStatus !== 'ACTIVE' || user.deletedAt) {
    await revokeFamily(claimed.familyId);
    throw ApiError.unauthorized('Account is not active');
  }

  const next = await issueRefreshToken(user, meta, claimed.familyId);
  await RefreshToken.updateOne(
    { _id: claimed._id, revokedAt: now, replacedByHash: null },
    { $set: { replacedByHash: sha256(next) } }
  );
  return { user, refreshToken: next, familyId: claimed.familyId };
}

async function revokeRefreshToken(token) {
  if (!token) return;
  const record = await RefreshToken.findOne({ tokenHash: sha256(token) }).lean();
  if (!record) return;
  await revokeFamily(record.familyId);
}

function hashPasswordResetToken(token) {
  return sha256(token);
}

function generatePasswordResetToken() {
  return crypto.randomBytes(32).toString('hex');
}

module.exports = {
  sha256,
  issueAccessToken,
  issueRefreshToken,
  verifyAccessToken,
  verifyRefreshToken,
  rotateRefreshToken,
  revokeRefreshToken,
  hashPasswordResetToken,
  generatePasswordResetToken
};
