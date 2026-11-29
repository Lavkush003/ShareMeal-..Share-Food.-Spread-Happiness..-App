'use strict';

const User = require('../models/User');
const DonorProfile = require('../models/DonorProfile');
const NgoProfile = require('../models/NgoProfile');
const ApiError = require('../utils/ApiError');
const auditService = require('./auditService');
const authService = require('./authService');

const USER_FIELDS = {
  displayName: 'displayName',
  mobile: 'phone'
};

const DONOR_FIELDS = {
  organizationName: 'organizationName',
  donorCategory: 'category'
};

const NGO_FIELDS = {
  registrationNumber: 'registrationNumber',
  contactPersonName: 'contactPersonName',
  operatingArea: 'operatingArea',
  estimatedDistributionCapacity: 'estimatedDistributionCapacity'
};

function toApiError(error) {
  if (error instanceof ApiError) return error;
  if (error?.name === 'ValidationError') {
    return ApiError.badRequest('Document validation failed', error.errors);
  }
  if (error?.name === 'CastError') {
    return ApiError.badRequest('Invalid identifier', { path: error.path, value: String(error.value) });
  }
  return ApiError.internal('Profile could not be updated');
}

function buildLocation(value) {
  if (
    !value ||
    typeof value.latitude !== 'number' ||
    typeof value.longitude !== 'number'
  ) {
    return null;
  }
  return { type: 'Point', coordinates: [value.longitude, value.latitude] };
}

function updatedFields(body) {
  return Object.keys(body).filter((key) => body[key] !== undefined);
}

async function updateProfile(req) {
  try {
    const auth = req.auth;
    if (!auth?.userId) throw ApiError.unauthorized();
    const body = req.body || {};

    const user = await User.findById(auth.userId);
    if (!user || user.deletedAt) throw ApiError.unauthorized('Account not found');
    if (user.accountStatus !== 'ACTIVE') throw ApiError.forbidden('Account is suspended');

    for (const [source, target] of Object.entries(USER_FIELDS)) {
      if (body[source] !== undefined) user[target] = body[source];
    }
    await user.save();

    let profile = null;
    if (user.role === 'DONOR') {
      profile = await DonorProfile.findOne({ userId: user._id });
      if (profile) {
        for (const [source, target] of Object.entries(DONOR_FIELDS)) {
          if (body[source] !== undefined) profile[target] = body[source];
        }
        if (body.address !== undefined) profile.address = body.address;
        await profile.save();
      }
    } else if (user.role === 'NGO') {
      profile = await NgoProfile.findOne({ userId: user._id });
      if (profile) {
        if (body.ngoName !== undefined) profile.ngoName = body.ngoName;
        else if (body.organizationName !== undefined) profile.ngoName = body.organizationName;
        for (const [source, target] of Object.entries(NGO_FIELDS)) {
          if (body[source] !== undefined) profile[target] = body[source];
        }
        if (body.address !== undefined) profile.address = body.address;
        const location = buildLocation(body.address);
        if (location) profile.location = location;
        await profile.save();
      }
    }

    req.auth.user = user.toObject();
    if (user.role === 'DONOR' && profile) req.auth.donorProfile = profile.toObject();
    if (user.role === 'NGO' && profile) req.auth.ngoProfile = profile.toObject();

    await auditService.record({
      actorId: auth.userId,
      actorRole: auth.role,
      action: 'PROFILE_UPDATED',
      targetType: 'USER',
      targetId: auth.userId,
      metadata: { fields: updatedFields(body) },
      req
    });

    return authService.getMe(req);
  } catch (error) {
    throw toApiError(error);
  }
}

module.exports = { updateProfile };
