'use strict';

const User = require('../models/User');
const NgoProfile = require('../models/NgoProfile');
const DonorProfile = require('../models/DonorProfile');
const { verifyAccessToken } = require('../services/tokenService');
const ApiError = require('../utils/ApiError');

function getBearer(req) {
  const header = req.headers.authorization || '';
  const [scheme, token] = header.split(' ');
  if (scheme?.toLowerCase() !== 'bearer' || !token) {
    throw ApiError.unauthorized('Bearer access token required');
  }
  return token;
}

async function authenticate(req, _res, next) {
  try {
    const payload = verifyAccessToken(getBearer(req));
    const user = await User.findById(payload.sub).select('+passwordHash').lean();
    if (!user || user.deletedAt) throw ApiError.unauthorized('Account not found');
    if (user.accountStatus === 'SUSPENDED') {
      throw ApiError.forbidden('This account is suspended. Contact support for details.');
    }

    const donorProfile = user.role === 'DONOR'
      ? await DonorProfile.findOne({ userId: user._id }).lean()
      : null;
    const ngoProfile = user.role === 'NGO'
      ? await NgoProfile.findOne({ userId: user._id }).lean()
      : null;

    req.auth = {
      userId: user._id.toString(),
      role: user.role,
      accountStatus: user.accountStatus,
      user,
      donorProfile,
      ngoProfile
    };
    return next();
  } catch (error) {
    return next(error);
  }
}

function requireRole(...roles) {
  return (req, _res, next) => {
    if (!req.auth) return next(ApiError.unauthorized());
    if (!roles.includes(req.auth.role)) return next(ApiError.forbidden('Insufficient role'));
    return next();
  };
}

function requireVerifiedNgo(req, _res, next) {
  if (req.auth?.role !== 'NGO') return next(ApiError.forbidden('NGO role required'));
  if (req.auth.ngoProfile?.verificationStatus !== 'VERIFIED') {
    return next(ApiError.forbidden('NGO verification is required'));
  }
  return next();
}

function requireOwnership(idParam, selector = 'userId') {
  return (req, _res, next) => {
    if (!req.auth) return next(ApiError.unauthorized());
    const target = req.params[idParam] || req.body?.[selector] || req.query?.[selector];
    if (!target) return next(ApiError.badRequest(`Missing ${idParam}`));
    if (target.toString() !== req.auth.userId) return next(ApiError.forbidden('Ownership check failed'));
    return next();
  };
}

module.exports = { authenticate, requireRole, requireVerifiedNgo, requireOwnership };
