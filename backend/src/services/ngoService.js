'use strict';

const mongoose = require('mongoose');

const ApiError = require('../utils/ApiError');
const NgoProfile = require('../models/NgoProfile');
const FoodDonation = require('../models/FoodDonation');
const auditService = require('../services/auditService');
const { parsePagination, paginated } = require('../utils/http');

const PROFILE_FIELDS = [
  'ngoName',
  'registrationNumber',
  'contactPersonName',
  'address',
  'operatingArea',
  'estimatedDistributionCapacity'
];
const RESUBMITTABLE_STATUSES = ['NOT_SUBMITTED', 'REJECTED'];
const REQUESTABLE_DONATION_STATUSES = ['PUBLISHED', 'PARTIALLY_ALLOCATED'];
const EARTH_RADIUS_KM = 6371;

let VerificationDocument = null;
try {
  VerificationDocument = require('../models/VerificationDocument');
} catch {
  VerificationDocument = null;
}

function isValidObjectId(value) {
  const text = String(value);
  return /^[a-fA-F0-9]{24}$/.test(text) && mongoose.Types.ObjectId.isValid(text);
}

function buildLocation(address) {
  if (
    address?.latitude === undefined ||
    address.latitude === null ||
    address?.longitude === undefined ||
    address.longitude === null
  ) {
    return null;
  }
  const latitude = Number(address.latitude);
  const longitude = Number(address.longitude);
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;
  return { type: 'Point', coordinates: [longitude, latitude] };
}

async function findProfile(auth) {
  if (!auth) throw ApiError.unauthorized();
  const profile = await NgoProfile.findOne({ userId: auth.userId });
  if (!profile) throw ApiError.notFound('NGO profile not found');
  return profile;
}

function verificationSnapshot(profile, auth) {
  const documentCount = Array.isArray(profile.verificationDocumentIds)
    ? profile.verificationDocumentIds.length
    : 0;
  return {
    status: profile.verificationStatus,
    rejectionReason: profile.verificationRejectionReason ?? null,
    documentInfo: profile.verificationDocumentInfo || '',
    documentCount,
    submittedAt: profile.verificationSubmittedAt ?? null,
    reviewedAt: profile.verificationReviewedAt ?? null,
    accountStatus: auth?.user?.accountStatus || auth?.accountStatus || 'ACTIVE'
  };
}

async function getProfile(auth) {
  return findProfile(auth);
}

async function updateProfile(auth, body = {}) {
  const profile = await findProfile(auth);
  for (const field of PROFILE_FIELDS) {
    if (body[field] !== undefined) profile[field] = body[field];
  }
  if (body.address) {
    const location = buildLocation(body.address);
    if (location) profile.location = location;
  }
  await profile.save();
  return profile;
}

async function submitVerification(auth, body = {}, req) {
  const documentInfo = String(body.documentInfo ?? '').trim();
  if (!documentInfo) throw ApiError.badRequest('documentInfo is required');

  const profile = await findProfile(auth);
  const previousStatus = profile.verificationStatus || 'NOT_SUBMITTED';
  if (!RESUBMITTABLE_STATUSES.includes(previousStatus)) {
    throw ApiError.conflict('Verification cannot be submitted from the current status', {
      status: previousStatus
    });
  }

  const documentRefs = Array.isArray(body.documentRefs) ? body.documentRefs.map(String) : [];
  if (VerificationDocument) {
    const documents = documentRefs.length
      ? await VerificationDocument.insertMany(
          documentRefs.map((ref) => ({
            ownerId: auth.userId,
            ownerRole: 'NGO',
            purpose: 'NGO_VERIFICATION',
            storageKey: ref,
            originalName: ref,
            mimeType: 'application/octet-stream',
            size: 1
          }))
        )
      : [];
    profile.verificationDocumentIds = documents.map((document) => document._id);
    profile.verificationDocumentInfo = documentInfo;
  } else {
    const objectIdRefs = documentRefs.filter((ref) => isValidObjectId(ref));
    const stringRefs = documentRefs.filter((ref) => !isValidObjectId(ref));
    profile.verificationDocumentIds = objectIdRefs;
    profile.verificationDocumentInfo = [documentInfo, ...stringRefs].join('\n');
  }

  profile.verificationStatus = 'PENDING';
  profile.verificationRejectionReason = null;
  profile.verificationSubmittedAt = new Date();
  profile.verificationReviewedAt = null;
  await profile.save();

  await auditService.record({
    actorId: auth.userId,
    actorRole: auth.role || 'NGO',
    action: 'NGO_VERIFICATION_SUBMITTED',
    targetType: 'NgoProfile',
    targetId: profile._id,
    metadata: { previousStatus, status: 'PENDING', documentCount: documentRefs.length },
    req
  });

  return verificationSnapshot(profile, auth);
}

async function getVerificationStatus(auth) {
  const profile = await findProfile(auth);
  return verificationSnapshot(profile, auth);
}

function projectDiscoveryDonation(donation) {
  const value = typeof donation.toJSON === 'function' ? donation.toJSON() : { ...donation };
  const projected = { ...value };
  delete projected.location;
  projected.address = {
    city: donation.address?.city ?? null,
    state: donation.address?.state ?? null
  };
  return projected;
}

async function listNearbyDonations(auth, query = {}) {
  if (!auth) throw ApiError.unauthorized();
  if (auth.role !== 'NGO') throw ApiError.forbidden('NGO role required');
  if (auth.ngoProfile?.verificationStatus !== 'VERIFIED') {
    throw ApiError.forbidden('NGO verification is required');
  }

  const { page, pageSize, skip, limit } = parsePagination(query);
  const now = new Date();
  const deadlineFilter = { $gt: now };
  if (query.maxDeadlineHours !== undefined && query.maxDeadlineHours !== null) {
    deadlineFilter.$lte = new Date(now.getTime() + Number(query.maxDeadlineHours) * 3_600_000);
  }

  const filter = {
    status: { $in: REQUESTABLE_DONATION_STATUSES },
    pickupDeadline: deadlineFilter,
    safetyHold: { $ne: true },
    remainingQuantity: { $gt: 0 }
  };

  let nearCoordinates = null;
  let maxDistance = null;
  if (
    query.latitude !== undefined &&
    query.latitude !== null &&
    query.longitude !== undefined &&
    query.longitude !== null
  ) {
    const latitude = Number(query.latitude);
    const longitude = Number(query.longitude);
    const radiusKm = Number(query.radiusKm ?? 25);
    if (Number.isFinite(latitude) && Number.isFinite(longitude) && Number.isFinite(radiusKm) && radiusKm > 0) {
      nearCoordinates = [longitude, latitude];
      maxDistance = radiusKm / EARTH_RADIUS_KM;
      filter.location = {
        $near: {
          $geometry: { type: 'Point', coordinates: nearCoordinates },
          $maxDistance: maxDistance
        }
      };
    }
  }

  if (query.category) filter.category = query.category;
  if (query.classification) filter.classification = query.classification;
  if (query.city) filter['address.city'] = query.city;

  const countFilter = { ...filter };
  if (countFilter.location?.$near) {
    countFilter.location = {
      $geoWithin: { $centerSphere: [nearCoordinates, maxDistance] }
    };
  }

  let donationQuery = FoodDonation.find(filter);
  if (!filter.location) donationQuery = donationQuery.sort({ pickupDeadline: 1 });

  const [items, total] = await Promise.all([
    donationQuery.skip(skip).limit(limit),
    FoodDonation.countDocuments(countFilter)
  ]);

  return paginated(items.map(projectDiscoveryDonation), total, page, pageSize);
}

module.exports = {
  getProfile,
  updateProfile,
  submitVerification,
  getVerificationStatus,
  listNearbyDonations
};
