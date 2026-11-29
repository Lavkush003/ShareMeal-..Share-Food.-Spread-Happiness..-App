'use strict';

const mongoose = require('mongoose');

const ApiError = require('../utils/ApiError');
const FoodDonation = require('../models/FoodDonation');
const DonationRequest = require('../models/DonationRequest');
const Complaint = require('../models/Complaint');
const safetyService = require('../services/safetyService');
const auditService = require('../services/auditService');
const { parsePagination, paginated } = require('../utils/http');

const BLOCKING_REQUEST_STATUSES = ['APPROVED', 'PICKUP_SCHEDULED', 'COLLECTED'];
const ALLOCATED_REQUEST_STATUSES = ['APPROVED', 'PICKUP_SCHEDULED', 'COLLECTED', 'DISTRIBUTED', 'COMPLETED'];
const UPDATE_FIELDS = [
  'title',
  'description',
  'category',
  'images',
  'quantity',
  'quantityUnit',
  'customQuantityUnit',
  'classification',
  'preparedAt',
  'pickupWindowStart',
  'pickupDeadline',
  'storageConditions',
  'packaging',
  'allergenInformation',
  'foodConditionDeclared',
  'address',
  'contactPerson',
  'contactPhone',
  'specialInstructions'
];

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

function mapCreateBody(body) {
  const location = buildLocation(body.address);
  return {
    title: body.title,
    description: body.description,
    category: body.category,
    images: body.images ?? [],
    quantity: body.quantity,
    quantityUnit: body.quantityUnit,
    customQuantityUnit: body.customQuantityUnit ?? null,
    classification: body.classification,
    preparedAt: body.preparedAt,
    pickupWindowStart: body.pickupWindowStart,
    pickupDeadline: body.pickupDeadline,
    storageConditions: body.storageConditions,
    packaging: body.packaging,
    allergenInformation: body.allergenInformation,
    foodConditionDeclared: body.foodConditionDeclared,
    address: body.address,
    contactPerson: body.contactPerson,
    contactPhone: body.contactPhone,
    specialInstructions: body.specialInstructions ?? null,
    remainingQuantity: body.quantity,
    status: 'PUBLISHED',
    ...(location ? { location } : {})
  };
}

async function findDonation(id) {
  if (!isValidObjectId(id)) throw ApiError.notFound('Donation not found');
  const donation = await FoodDonation.findById(id);
  if (!donation) throw ApiError.notFound('Donation not found');
  return donation;
}

function assertOwner(donation, auth) {
  if (!auth) throw ApiError.unauthorized();
  if (!donation.donorId || donation.donorId.toString() !== String(auth.userId)) {
    throw ApiError.forbidden('Ownership check failed');
  }
}

async function findOwnedDonation(id, auth) {
  const donation = await findDonation(id);
  assertOwner(donation, auth);
  return donation;
}

async function create(auth, body) {
  return FoodDonation.create({
    donorId: auth.userId,
    ...mapCreateBody(body)
  });
}

async function listMine(auth, query = {}) {
  if (!auth) throw ApiError.unauthorized();
  const { page, pageSize, skip, limit } = parsePagination(query);
  const filter = { donorId: auth.userId };
  if (query.status) filter.status = query.status;

  const [items, total] = await Promise.all([
    FoodDonation.find(filter).sort({ createdAt: -1 }).skip(skip).limit(limit),
    FoodDonation.countDocuments(filter)
  ]);
  return paginated(items, total, page, pageSize);
}

function projectPublicDonation(value) {
  const projected = { ...value };
  delete projected.location;
  delete projected.contactPerson;
  delete projected.contactPhone;
  delete projected.specialInstructions;
  projected.address = {
    city: value.address?.city ?? null,
    state: value.address?.state ?? null
  };
  return projected;
}

async function getById(id, auth) {
  const donation = await findDonation(id);
  const isOwner =
    auth?.role === 'DONOR' &&
    Boolean(donation.donorId) &&
    donation.donorId.toString() === String(auth.userId);
  const canViewPrivateDetails =
    auth?.role === 'ADMIN' ||
    isOwner ||
    (auth?.role === 'NGO' && auth.ngoProfile?.verificationStatus === 'VERIFIED');
  const complaints = await Complaint.find({
    donationId: donation._id,
    status: { $in: ['OPEN', 'UNDER_REVIEW'] }
  }).lean();
  const value = typeof donation.toJSON === 'function' ? donation.toJSON() : { ...donation };
  return {
    ...(canViewPrivateDetails ? value : projectPublicDonation(value)),
    safetyAssessment: safetyService.evaluateDonation(donation, complaints)
  };
}

async function findBlockingRequest(donationId) {
  return DonationRequest.findOne({
    donationId,
    status: { $in: BLOCKING_REQUEST_STATUSES }
  }).lean();
}

async function calculateAllocatedQuantity(donationId) {
  const result = await DonationRequest.aggregate([
    { $match: { donationId, status: { $in: ALLOCATED_REQUEST_STATUSES } } },
    {
      $group: {
        _id: null,
        allocated: { $sum: { $ifNull: ['$approvedQuantity', 0] } }
      }
    }
  ]);
  return result[0]?.allocated ?? 0;
}

async function update(id, auth, body = {}) {
  const donation = await findOwnedDonation(id, auth);

  const blockingRequest = await findBlockingRequest(donation._id);
  if (blockingRequest) {
    throw ApiError.conflict('Donation cannot be edited after allocation', {
      requestId: blockingRequest._id.toString(),
      status: blockingRequest.status
    });
  }

  const allocatedQuantity = await calculateAllocatedQuantity(donation._id);
  const nextQuantity = body.quantity === undefined ? donation.quantity : body.quantity;
  if (nextQuantity < allocatedQuantity) {
    throw ApiError.conflict('Quantity cannot drop below allocated quantity', {
      allocatedQuantity,
      requestedQuantity: nextQuantity
    });
  }

  const updates = {};
  for (const field of UPDATE_FIELDS) {
    if (body[field] !== undefined) updates[field] = body[field];
  }
  if (updates.address) {
    const location = buildLocation(updates.address);
    if (location) updates.location = location;
  }

  Object.assign(donation, updates);
  donation.quantity = nextQuantity;
  donation.remainingQuantity = Math.max(0, nextQuantity - allocatedQuantity);
  await donation.save();
  return donation;
}

async function remove(id, auth) {
  const donation = await findOwnedDonation(id, auth);
  const activeStatuses = DonationRequest.ACTIVE_REQUEST_STATUSES || [
    'PENDING',
    'APPROVED',
    'PICKUP_SCHEDULED',
    'COLLECTED',
    'DISTRIBUTED'
  ];
  const activeRequest = await DonationRequest.findOne({
    donationId: donation._id,
    status: { $in: activeStatuses }
  }).lean();

  if (activeRequest) {
    throw ApiError.conflict('Donation has an active request', {
      requestId: activeRequest._id.toString(),
      status: activeRequest.status
    });
  }

  donation.status = 'CANCELLED';
  await donation.save();
  return donation;
}

async function cancel(id, auth, req) {
  const donation = await findOwnedDonation(id, auth);
  const previousStatus = donation.status;
  donation.status = 'CANCELLED';
  donation.remainingQuantity = 0;
  await donation.save();

  await auditService.record({
    actorId: auth.userId,
    actorRole: auth.role || 'DONOR',
    action: 'DONATION_CANCELLED',
    targetType: 'FoodDonation',
    targetId: donation._id,
    metadata: { previousStatus, remainingQuantity: 0 },
    req
  });

  return donation;
}

async function listRequests(id, auth, query = {}) {
  const donation = await findOwnedDonation(id, auth);
  const { page, pageSize, skip, limit } = parsePagination(query);
  const filter = { donationId: donation._id };
  if (query.status) filter.status = query.status;

  const [items, total] = await Promise.all([
    DonationRequest.find(filter).sort({ createdAt: -1 }).skip(skip).limit(limit),
    DonationRequest.countDocuments(filter)
  ]);
  return paginated(items, total, page, pageSize);
}

module.exports = { create, listMine, getById, update, remove, cancel, listRequests };
