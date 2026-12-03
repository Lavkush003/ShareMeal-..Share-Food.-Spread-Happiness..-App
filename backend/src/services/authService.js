'use strict';

const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');

const ApiError = require('../utils/ApiError');
const { parsePagination, paginated } = require('../utils/http');
const env = require('../config/env');
const User = require('../models/User');
const DonorProfile = require('../models/DonorProfile');
const NgoProfile = require('../models/NgoProfile');
const RefreshToken = require('../models/RefreshToken');
const PasswordResetToken = require('../models/PasswordResetToken');
const VerificationDocument = require('../models/VerificationDocument');
const tokenService = require('./tokenService');
const auditService = require('./auditService');

const SUSPENDED_MESSAGE = 'This account is suspended. Contact support for details.';
const INVALID_CREDENTIALS_MESSAGE = 'Invalid email or password';
const RESET_TOKEN_MESSAGE = 'Invalid or expired password reset token';
const EMAIL_NOT_CONFIGURED_MESSAGE = 'Password reset email delivery is not configured';

function toPlain(value) {
  if (value && typeof value.toObject === 'function') return value.toObject();
  return value || {};
}

function requestMeta(req) {
  return {
    userAgent: req?.headers?.['user-agent'] || null,
    ip: req?.ip || null
  };
}

function isApiError(error) {
  return Boolean(
    error instanceof ApiError ||
      (error && Number.isInteger(error.status) && typeof error.code === 'string')
  );
}

function toApiError(error) {
  if (isApiError(error)) return error;
  if (error?.code === 11000) {
    return ApiError.conflict('An account with this email already exists.');
  }
  if (error?.name === 'ValidationError') {
    const details = Object.values(error.errors || {}).map((item) => ({
      path: item.path,
      message: item.message
    }));
    return ApiError.badRequest('Request validation failed', details);
  }
  if (error?.name === 'CastError') return ApiError.badRequest('Invalid identifier');
  return ApiError.internal();
}

async function safeAudit(entry) {
  try {
    await auditService.record(entry);
  } catch {
    return null;
  }
}

function publicUser(user) {
  const source = toPlain(user);
  if (!source || !Object.keys(source).length) return null;
  return {
    id: source._id?.toString?.() || source.id,
    email: source.email,
    phone: source.phone || '',
    displayName: source.displayName,
    role: ['NGO', 'DONOR', 'ADMIN'].includes(source.role) ? source.role : undefined,
    accountStatus: source.accountStatus,
    lastLoginAt: source.lastLoginAt,
    createdAt: source.createdAt,
    updatedAt: source.updatedAt
  };
}

function publicProfile(profile) {
  const source = toPlain(profile);
  if (!source || !Object.keys(source).length) return null;
  const { _id, __v, userId, verificationDocumentIds, ...rest } = source;
  return {
    id: _id?.toString?.() || source.id,
    ...rest
  };
}

async function loadProfile(user) {
  const role = toPlain(user).role;
  const Model = role === 'NGO' ? NgoProfile : role === 'DONOR' ? DonorProfile : null;
  if (!Model || !user?._id) return null;
  const query = Model.findOne({ userId: user._id });
  return typeof query?.lean === 'function' ? await query.lean() : await query;
}

async function buildTokenPair(user, profile, req) {
  const accessToken = await tokenService.issueAccessToken(user, profile);
  const refreshToken = await tokenService.issueRefreshToken(user, requestMeta(req));
  let expiresIn;
  if (typeof accessToken === 'string') {
    try {
      const decoded = jwt.decode(accessToken);
      if (
        decoded &&
        Number.isFinite(decoded.exp) &&
        Number.isFinite(decoded.iat) &&
        decoded.exp >= decoded.iat
      ) {
        expiresIn = decoded.exp - decoded.iat;
      }
    } catch {
      expiresIn = undefined;
    }
  }
  return {
    accessToken,
    refreshToken,
    ...(expiresIn !== undefined ? { expiresIn } : {})
  };
}

async function createProfile(role, data, user) {
  if (role === 'NGO') {
    const address = data.address || {};
    return NgoProfile.create({
      userId: user._id,
      ngoName: data.ngoName,
      registrationNumber: data.registrationNumber ?? '',
      contactPersonName: data.contactPersonName,
      address,
      operatingArea: data.operatingArea,
      estimatedDistributionCapacity: data.estimatedDistributionCapacity,
      verificationDocumentInfo: data.verificationDocumentInfo ?? '',
      location: {
        type: 'Point',
        coordinates: [address.longitude ?? 0, address.latitude ?? 0]
      }
    });
  }

  return DonorProfile.create({
    userId: user._id,
    fullName: data.fullName,
    organizationName: data.organizationName ?? '',
    category: data.category,
    address: data.address,
    verificationCategory: data.verificationCategory ?? null,
    verificationDocumentInfo: data.verificationDocumentInfo ?? ''
  });
}

async function linkProfile(user, role, profile) {
  const field = role === 'NGO' ? 'ngoProfileId' : 'donorProfileId';
  if (user && typeof user.save === 'function') {
    user[field] = profile._id;
    await user.save();
    return;
  }
  await User.updateOne({ _id: user._id }, { $set: { [field]: profile._id } });
}

async function rollbackRegistration(user, profile, role) {
  try {
    if (profile?._id) {
      const Model = role === 'NGO' ? NgoProfile : DonorProfile;
      await Model.deleteOne({ _id: profile._id });
    }
  } catch (error) {
    void error;
  }
  try {
    if (user?._id) await User.deleteOne({ _id: user._id });
  } catch (error) {
    void error;
  }
}

async function updateLastLogin(user) {
  const lastLoginAt = new Date();
  user.lastLoginAt = lastLoginAt;
  if (typeof User.updateOne === 'function') {
    await User.updateOne({ _id: user._id }, { $set: { lastLoginAt } });
    return;
  }
  if (typeof user.save === 'function') await user.save();
}

function extractRefreshToken(req) {
  const bodyToken = req?.body?.refreshToken || req?.body?.refresh_token;
  if (typeof bodyToken === 'string' && bodyToken.trim()) return bodyToken.trim();
  const headers = req?.headers || {};
  for (const name of ['x-refresh-token', 'refresh-token', 'refreshtoken', 'refresh_token']) {
    const value = headers[name];
    if (typeof value === 'string' && value.trim()) {
      return value.trim().replace(/^Bearer\s+/i, '');
    }
  }
  return null;
}

function normalizeClientRole(user) {
  const role = toPlain(user).role;
  return ['DONOR', 'NGO', 'ADMIN'].includes(role) ? role : null;
}

async function verificationSummary(user, profile, req) {
  const role = normalizeClientRole(user) || 'DONOR';
  const purpose = role === 'NGO' ? 'NGO_VERIFICATION' : 'DONOR_VERIFICATION';
  const filter = { ownerId: user._id, purpose };
  const { page, pageSize, skip, limit } = parsePagination(req?.query || {});

  let query = VerificationDocument.find(filter);
  let queryPaged = false;
  if (typeof query?.sort === 'function') query = query.sort({ createdAt: -1 });
  if (typeof query?.skip === 'function') {
    query = query.skip(skip);
    queryPaged = true;
  }
  if (typeof query?.limit === 'function') {
    query = query.limit(limit);
    queryPaged = true;
  }
  const found = typeof query?.lean === 'function' ? await query.lean() : await query;
  let documents = Array.isArray(found) ? found : found ? [found] : [];
  if (!queryPaged) documents = documents.slice(skip, skip + limit);

  let total = documents.length;
  if (typeof VerificationDocument.countDocuments === 'function') {
    total = await VerificationDocument.countDocuments(filter);
  }

  const items = documents.map((document) => {
    const source = toPlain(document);
    return {
      id: source._id?.toString?.() || source.id,
      originalName: source.originalName,
      mimeType: source.mimeType,
      size: source.size,
      scanStatus: source.scanStatus,
      createdAt: source.createdAt
    };
  });

  const source = toPlain(profile);
  return {
    status: source.verificationStatus || 'NOT_SUBMITTED',
    category: role === 'DONOR' ? source.verificationCategory || null : null,
    submittedAt: source.verificationSubmittedAt || null,
    reviewedAt: source.verificationReviewedAt || null,
    rejectionReason: source.verificationRejectionReason || null,
    documentCount: total,
    documents: paginated(items, total, page, pageSize)
  };
}

async function markResetTokenUsed(resetToken, usedAt) {
  const source = toPlain(resetToken);
  if (typeof resetToken.save === 'function') {
    resetToken.usedAt = usedAt;
    await resetToken.save();
    return;
  }
  if (typeof PasswordResetToken.updateOne === 'function' && source._id) {
    await PasswordResetToken.updateOne({ _id: source._id }, { $set: { usedAt } });
  }
}

async function updatePassword(user, passwordHash, passwordChangedAt) {
  if (user) {
    user.passwordHash = passwordHash;
    user.passwordChangedAt = passwordChangedAt;
  }
  if (typeof User.updateOne === 'function' && user?._id) {
    await User.updateOne(
      { _id: user._id },
      { $set: { passwordHash, passwordChangedAt } }
    );
    return;
  }
  if (typeof user?.save === 'function') await user.save();
}

async function register(data, req) {
  try {
    const role = data?.role === 'NGO' ? 'NGO' : 'DONOR';
    const existing = await User.findOne({ email: data.email });
    if (existing) throw ApiError.conflict('An account with this email already exists.');

    const passwordHash = await bcrypt.hash(data.password, env.bcryptRounds);
    const user = await User.create({
      email: data.email,
      phone: data.phone,
      passwordHash,
      role,
      displayName: data.displayName,
      accountStatus: 'ACTIVE'
    });

    let profile = null;
    try {
      profile = await createProfile(role, data, user);
      await linkProfile(user, role, profile);
    } catch (error) {
      await rollbackRegistration(user, profile, role);
      throw error;
    }

    const tokens = await buildTokenPair(user, profile, req);
    await safeAudit({
      actorId: user._id,
      actorRole: user.role,
      action: 'REGISTER',
      targetType: 'USER',
      targetId: user._id,
      metadata: { role: user.role },
      req
    });

    return { user: publicUser(user), tokens };
  } catch (error) {
    throw toApiError(error);
  }
}

async function login(data, req) {
  try {
    const query = User.findOne({ email: data.email });
    const user = typeof query?.select === 'function' ? await query.select('+passwordHash') : await query;
    if (!user || user.deletedAt) throw ApiError.unauthorized(INVALID_CREDENTIALS_MESSAGE);
    if (!normalizeClientRole(user)) throw ApiError.unauthorized(INVALID_CREDENTIALS_MESSAGE);
    if (user.accountStatus === 'SUSPENDED') throw ApiError.forbidden(SUSPENDED_MESSAGE);
    if (user.accountStatus !== 'ACTIVE') throw ApiError.unauthorized('Account is not active');

    const validPassword = await bcrypt.compare(data.password, user.passwordHash || '');
    if (!validPassword) throw ApiError.unauthorized(INVALID_CREDENTIALS_MESSAGE);

    await updateLastLogin(user);
    const profile = await loadProfile(user);
    const tokens = await buildTokenPair(user, profile, req);
    await safeAudit({
      actorId: user._id,
      actorRole: user.role,
      action: 'LOGIN',
      targetType: 'USER',
      targetId: user._id,
      metadata: { rememberSession: Boolean(data.rememberSession) },
      req
    });

    return { user: publicUser(user), tokens };
  } catch (error) {
    throw toApiError(error);
  }
}

async function refresh(req) {
  try {
    const token = extractRefreshToken(req);
    if (!token) throw ApiError.badRequest('refreshToken is required');

    const rotated = await tokenService.rotateRefreshToken(token, requestMeta(req));
    if (!normalizeClientRole(rotated.user)) throw ApiError.unauthorized('Account is not active');

    const profile = await loadProfile(rotated.user);
    const accessToken = tokenService.issueAccessToken(rotated.user, profile);
    const decoded = jwt.decode(accessToken);
    const tokens = {
      accessToken,
      refreshToken: rotated.refreshToken,
      ...(decoded?.exp && decoded?.iat ? { expiresIn: decoded.exp - decoded.iat } : {})
    };
    return { user: publicUser(rotated.user), tokens };
  } catch (error) {
    throw toApiError(error);
  }
}

async function logout(req) {
  try {
    if (!req?.auth) throw ApiError.unauthorized();
    const token = extractRefreshToken(req);
    await tokenService.revokeRefreshToken(token);
    const user = req.auth.user || { _id: req.auth.userId, role: req.auth.role };
    await safeAudit({
      actorId: user._id || req.auth.userId,
      actorRole: normalizeClientRole(user) || req.auth.role,
      action: 'LOGOUT',
      targetType: 'USER',
      targetId: user._id || req.auth.userId,
      metadata: { tokenProvided: Boolean(token) },
      req
    });
    return { success: true };
  } catch (error) {
    throw toApiError(error);
  }
}

// Password reset tokens are not issued by this API; they must be provisioned out-of-band until an email provider exists.
async function forgotPassword() {
  const provider = String(env.emailProvider || 'none').toLowerCase();
  if (provider === 'none' || !provider) throw ApiError.unavailable(EMAIL_NOT_CONFIGURED_MESSAGE);
  throw ApiError.unavailable('Password reset email delivery is not implemented; request an out-of-band reset token');
}

async function resetPassword(data, req) {
  try {
    const tokenHash = tokenService.hashPasswordResetToken(data.token);
    const resetToken = await PasswordResetToken.findOne({ tokenHash });
    if (!resetToken) throw ApiError.badRequest(RESET_TOKEN_MESSAGE);

    const tokenSource = toPlain(resetToken);
    if (tokenSource.usedAt) throw ApiError.badRequest(RESET_TOKEN_MESSAGE);
    if (!tokenSource.expiresAt || new Date(tokenSource.expiresAt).getTime() <= Date.now()) {
      throw ApiError.badRequest(RESET_TOKEN_MESSAGE);
    }

    const user = await User.findById(tokenSource.userId);
    if (!user || user.deletedAt) throw ApiError.badRequest(RESET_TOKEN_MESSAGE);

    const passwordHash = await bcrypt.hash(data.password, env.bcryptRounds);
    const passwordChangedAt = new Date();
    await updatePassword(user, passwordHash, passwordChangedAt);
    await markResetTokenUsed(resetToken, passwordChangedAt);
    await RefreshToken.updateMany({ userId: user._id }, { $set: { revokedAt: passwordChangedAt } });
    await safeAudit({
      actorId: user._id,
      actorRole: normalizeClientRole(user) || user.role,
      action: 'PASSWORD_RESET',
      targetType: 'USER',
      targetId: user._id,
      metadata: { tokenConsumed: true },
      req
    });

    return { success: true };
  } catch (error) {
    throw toApiError(error);
  }
}

async function getMe(req) {
  try {
    const user = req?.auth?.user;
    if (!user) throw ApiError.unauthorized();
    if (!normalizeClientRole(user)) throw ApiError.unauthorized();

    const role = normalizeClientRole(user);
    const profile =
      role === 'DONOR' ? req.auth.donorProfile : role === 'NGO' ? req.auth.ngoProfile : null;
    const resolvedProfile = profile || (await loadProfile(user));

    return {
      user: publicUser(user),
      profile: publicProfile(resolvedProfile),
      verification: await verificationSummary(user, resolvedProfile, req)
    };
  } catch (error) {
    throw toApiError(error);
  }
}

module.exports = {
  register,
  login,
  refresh,
  logout,
  forgotPassword,
  resetPassword,
  getMe
};
