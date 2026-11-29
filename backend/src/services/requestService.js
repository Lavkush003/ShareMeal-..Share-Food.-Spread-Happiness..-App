'use strict';

const FoodDonation = require('../models/FoodDonation');
const DonationRequest = require('../models/DonationRequest');
const NgoProfile = require('../models/NgoProfile');
const User = require('../models/User');
const ApiError = require('../utils/ApiError');
const { parsePagination, paginated } = require('../utils/http');
const safetyService = require('./safetyService');
const auditService = require('./auditService');
const notificationService = require('./notificationService');

const REQUESTABLE_DONATION_STATUSES = ['PUBLISHED', 'PARTIALLY_ALLOCATED'];
const ALLOCATABLE_DONATION_STATUSES = ['PUBLISHED', 'PARTIALLY_ALLOCATED', 'FULLY_ALLOCATED'];
const ALLOCATED_REQUEST_STATUSES = ['APPROVED', 'PICKUP_SCHEDULED'];
const CANCELLABLE_REQUEST_STATUSES = ['PENDING', ...ALLOCATED_REQUEST_STATUSES];
const ACTIVE_REQUEST_STATUSES = DonationRequest.ACTIVE_REQUEST_STATUSES || [
  'PENDING',
  'APPROVED',
  'PICKUP_SCHEDULED',
  'COLLECTED',
  'DISTRIBUTED'
];
const OBJECT_ID_PATTERN = /^[a-fA-F0-9]{24}$/;

function conflict(code, message, details) {
  return new ApiError(409, code, message, details);
}

function invalidTransition(message, details) {
  return conflict('INVALID_TRANSITION', message || 'Invalid request state transition', details);
}

function withApiError(handler) {
  return (async () => {
    try {
      return await handler();
    } catch (error) {
      if (error instanceof ApiError) throw error;
      if (error?.code === 11000) {
        throw conflict('DUPLICATE_REQUEST', 'Duplicate value', { keyPattern: error.keyPattern });
      }
      if (error?.name === 'ValidationError') {
        throw ApiError.badRequest('Document validation failed', error.errors);
      }
      if (error?.name === 'CastError') {
        throw ApiError.badRequest('Invalid identifier', { path: error.path, value: String(error.value) });
      }
      throw ApiError.internal('Request operation could not be completed');
    }
  })();
}

function isAuthLike(value) {
  return Boolean(
    value &&
      typeof value === 'object' &&
      (value.userId || value.role || value.ngoProfile || value.donorProfile)
  );
}

function isRequestLike(value) {
  return Boolean(
    value &&
      typeof value === 'object' &&
      ('body' in value || 'params' in value || 'query' in value || 'headers' in value || 'auth' in value)
  );
}

function normalize(first, second, third, fourth) {
  if (isRequestLike(first)) {
    const data = {
      ...(first.body || {}),
      ...(first.params || {}),
      ...(first.query || {})
    };
    const key = first.headers?.['idempotency-key'];
    if (key && !data.idempotencyKey) data.idempotencyKey = key;
    return { data, auth: first.auth || second || {}, req: first };
  }

  if (typeof first === 'string') {
    if (isAuthLike(second) && !fourth) {
      return { data: { id: first }, auth: second, req: third };
    }
    return { data: { id: first, ...(second || {}) }, auth: third || {}, req: fourth };
  }

  const data = { ...(first || {}) };
  return {
    data,
    auth: second || data.auth || {},
    req: third || undefined
  };
}

function ensureAuth(auth) {
  const userId = auth?.userId;
  if (!userId) throw ApiError.unauthorized();
  return String(userId);
}

function roleOf(auth) {
  if (auth?.role) return String(auth.role).toUpperCase();
  if (auth?.ngoProfile) return 'NGO';
  if (auth?.donorProfile) return 'DONOR';
  return null;
}

function ensureObjectId(value, label) {
  if (!OBJECT_ID_PATTERN.test(String(value || ''))) {
    throw ApiError.badRequest(`Invalid ${label}`, { field: label });
  }
  return String(value);
}

function serialize(value) {
  if (value === null || value === undefined) return value;
  if (Array.isArray(value)) return value.map(serialize);

  const source = typeof value.toObject === 'function' ? value.toObject() : value;
  const result = { ...source };
  for (const key of ['_id', 'donationId', 'donorId', 'ngoId']) {
    if (result[key] !== null && result[key] !== undefined) result[key] = String(result[key]);
  }
  if (result._id) result.id = String(result._id);
  delete result._id;
  delete result.__v;
  return result;
}

async function writeAudit(req, { actorId, actorRole, action, targetId, note, metadata }) {
  await auditService.record({
    actorId: String(actorId),
    actorRole,
    action,
    targetType: 'DonationRequest',
    targetId: String(targetId),
    note: note || null,
    metadata: metadata || {},
    req: req?.headers ? req : undefined
  });
}

async function notifyOtherParty({ recipientId, type, title, body, requestId, donationId }) {
  if (!recipientId) return;
  await notificationService.create({
    recipientId,
    type,
    title,
    body,
    requestId: requestId || null,
    donationId: donationId || null
  });
}

async function ensureActiveVerifiedNgo(auth) {
  const userId = ensureAuth(auth);
  if (roleOf(auth) !== 'NGO') throw ApiError.forbidden('NGO role required');

  const user = await User.findById(userId).lean();
  if (!user || user.deletedAt) throw ApiError.unauthorized('Account not found');
  if (user.role !== 'NGO' || user.accountStatus !== 'ACTIVE') {
    throw ApiError.forbidden('Active NGO account required');
  }

  let ngoProfile = await NgoProfile.findOne({ userId: user._id }).lean();
  if (!ngoProfile && user.ngoProfileId) {
    ngoProfile = await NgoProfile.findById(user.ngoProfileId).lean();
  }
  if (!ngoProfile || ngoProfile.verificationStatus !== 'VERIFIED') {
    throw ApiError.forbidden('Verified NGO profile required');
  }

  return { user, ngoProfile };
}

function validateDonationForRequest(donation, expectedPickupAt, requestedQuantity, peopleToServe) {
  if (!donation) throw ApiError.notFound('Donation not found');
  if (!REQUESTABLE_DONATION_STATUSES.includes(donation.status)) {
    throw conflict('DONATION_NOT_REQUESTABLE', 'Donation is not accepting requests', {
      status: donation.status
    });
  }
  if (!(Number(donation.remainingQuantity) > 0)) {
    throw conflict('DONATION_NOT_REQUESTABLE', 'Donation has no remaining quantity');
  }

  const deadline = new Date(donation.pickupDeadline);
  if (Number.isNaN(deadline.getTime()) || deadline.getTime() <= Date.now()) {
    throw conflict('DONATION_NOT_REQUESTABLE', 'Donation pickup deadline has passed');
  }
  if (donation.safetyHold) {
    throw conflict('SAFETY_BLOCKED', 'Donation is under administrative review');
  }
  if (donation.foodConditionDeclared !== true) {
    throw conflict('SAFETY_BLOCKED', 'Complete food condition declaration is required');
  }

  const quantity = Number(requestedQuantity);
  const people = Number(peopleToServe);
  if (!Number.isInteger(quantity) || quantity <= 0) {
    throw ApiError.badRequest('Requested quantity must be a positive integer');
  }
  if (!Number.isInteger(people) || people <= 0) {
    throw ApiError.badRequest('People to serve must be a positive integer');
  }
  if (quantity > Number(donation.remainingQuantity)) {
    throw conflict('QUANTITY_EXCEEDED', 'Requested quantity exceeds remaining quantity', {
      requestedQuantity: quantity,
      remainingQuantity: donation.remainingQuantity
    });
  }

  const pickupAt = new Date(expectedPickupAt);
  if (Number.isNaN(pickupAt.getTime())) {
    throw ApiError.badRequest('Expected pickup time is invalid');
  }
  const windowStart = new Date(donation.pickupWindowStart);
  if (Number.isNaN(windowStart.getTime())) {
    throw conflict('DONATION_NOT_REQUESTABLE', 'Donation pickup window is invalid');
  }
  if (pickupAt.getTime() < windowStart.getTime() || pickupAt.getTime() > deadline.getTime()) {
    throw ApiError.badRequest('Expected pickup time is outside the donation pickup window');
  }

  const evaluation = safetyService.evaluateDonation(donation, [], Date.now());
  if (evaluation.isRequestBlocked) {
    throw conflict('SAFETY_BLOCKED', 'Donation is blocked by food safety rules', {
      warnings: evaluation.warnings
    });
  }

  return { quantity, people, evaluation };
}

function donorOwns(requestDoc, donation, auth, userId) {
  if (roleOf(auth) !== 'DONOR') return false;
  const donorId = String(donation?.donorId || requestDoc.donorId || '');
  return Boolean(donorId) && donorId === userId;
}

function ngoOwns(requestDoc, auth, userId) {
  if (roleOf(auth) !== 'NGO') return false;
  const ngoId = String(requestDoc.ngoId || '');
  return Boolean(ngoId) && ngoId === userId;
}

async function loadRequestAndDonation(requestId) {
  const requestDoc = await DonationRequest.findById(requestId).lean();
  if (!requestDoc) throw ApiError.notFound('Donation request not found');
  const donation = await FoodDonation.findById(requestDoc.donationId).lean();
  if (!donation) throw ApiError.notFound('Donation not found');
  return { requestDoc, donation };
}

async function decrementDonation(donation, quantity) {
  const result = await FoodDonation.updateOne(
    {
      _id: donation._id,
      status: { $in: ALLOCATABLE_DONATION_STATUSES },
      remainingQuantity: { $gte: quantity }
    },
    { $inc: { remainingQuantity: -quantity } }
  );
  if (!result.matchedCount) {
    throw conflict('QUANTITY_EXCEEDED', 'Donation cannot allocate the approved quantity', {
      status: donation.status,
      remainingQuantity: donation.remainingQuantity,
      approvedQuantity: quantity
    });
  }

  const fresh = await FoodDonation.findById(donation._id).lean();
  if (!fresh) throw ApiError.notFound('Donation not found');
  const nextStatus = Number(fresh.remainingQuantity) === 0 ? 'FULLY_ALLOCATED' : 'PARTIALLY_ALLOCATED';
  if (fresh.status !== nextStatus) {
    await FoodDonation.updateOne({ _id: donation._id }, { $set: { status: nextStatus } });
  }
  return fresh;
}

async function compensateDonation(donation, quantity) {
  const result = await FoodDonation.updateOne(
    { _id: donation._id },
    { $inc: { remainingQuantity: quantity } }
  );
  if (!result.matchedCount) return;

  const fresh = await FoodDonation.findById(donation._id).lean();
  if (!fresh) return;

  let status = fresh.status;
  const remaining = Number(fresh.remainingQuantity);
  if (remaining === 0) status = 'FULLY_ALLOCATED';
  else if (remaining >= Number(donation.quantity)) status = 'PUBLISHED';
  else if (status === 'FULLY_ALLOCATED') status = 'PARTIALLY_ALLOCATED';

  if (status !== fresh.status) {
    await FoodDonation.updateOne({ _id: donation._id }, { $set: { status } });
  }
}

async function releaseDonation(donationId, quantity) {
  const result = await FoodDonation.updateOne(
    { _id: donationId },
    { $inc: { remainingQuantity: quantity } }
  );
  if (!result.matchedCount) throw ApiError.notFound('Donation not found');

  const fresh = await FoodDonation.findById(donationId).lean();
  if (!fresh) throw ApiError.notFound('Donation not found');
  if (fresh.status === 'FULLY_ALLOCATED' && Number(fresh.remainingQuantity) > 0) {
    await FoodDonation.updateOne({ _id: donationId }, { $set: { status: 'PARTIALLY_ALLOCATED' } });
  }
  return fresh;
}

function parseApprovedQuantity(value) {
  const quantity = Number(value);
  if (!Number.isInteger(quantity) || quantity <= 0) {
    throw ApiError.badRequest('Approved quantity must be a positive integer');
  }
  return quantity;
}

function parseOptionalDate(value, field) {
  if (value === undefined || value === null || value === '') return null;
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    throw ApiError.badRequest(`${field} is invalid`, { field });
  }
  return parsed;
}

function submitRequest(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    await ensureActiveVerifiedNgo(auth);

    const donationId = ensureObjectId(data.donationId || data.id, 'donationId');
    const donation = await FoodDonation.findById(donationId).lean();
    const { quantity, people, evaluation } = validateDonationForRequest(
      donation,
      data.expectedPickupAt,
      data.requestedQuantity,
      data.peopleToServe
    );

    const ngoId = userId;
    const activeKey = `${donationId}:${ngoId}`;
    const duplicate = await DonationRequest.findOne({
      $or: [
        { activeKey },
        { donationId, ngoId, status: { $in: ACTIVE_REQUEST_STATUSES } }
      ]
    }).lean();
    if (duplicate) {
      throw conflict('DUPLICATE_REQUEST', 'An active request already exists for this donation and NGO');
    }

    const created = await DonationRequest.create({
      donationId,
      donorId: donation.donorId,
      ngoId,
      requestedQuantity: quantity,
      approvedQuantity: null,
      peopleToServe: people,
      expectedPickupAt: new Date(data.expectedPickupAt),
      notes: data.notes ?? null,
      status: 'PENDING',
      activeKey,
      idempotencyKey: data.idempotencyKey || null
    });

    await writeAudit(req, {
      actorId: userId,
      actorRole: 'NGO',
      action: 'REQUEST_SUBMITTED',
      targetId: created._id,
      metadata: {
        donationId,
        ngoId,
        requestedQuantity: quantity,
        peopleToServe: people,
        safetyWarnings: evaluation.warnings.length
      }
    });
    await notifyOtherParty({
      recipientId: donation.donorId,
      type: 'NEW_DONATION_REQUEST',
      title: 'New donation request',
      body: `${donation.title}: ${quantity} ${donation.quantityUnit || 'unit(s)'} requested.`,
      requestId: created._id,
      donationId: donation._id
    });

    return serialize(created);
  });
}

function approveRequest(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    if (roleOf(auth) !== 'DONOR') throw ApiError.forbidden('DONOR role required');

    const requestId = ensureObjectId(data.id || data.requestId, 'request id');
    const { requestDoc, donation } = await loadRequestAndDonation(requestId);
    if (!donorOwns(requestDoc, donation, auth, userId)) {
      throw ApiError.forbidden('Only the donation owner can approve this request');
    }
    if (requestDoc.status !== 'PENDING') {
      throw invalidTransition('Only PENDING requests can be approved', { status: requestDoc.status });
    }

    const quantity = parseApprovedQuantity(data.approvedQuantity);
    if (quantity > Number(requestDoc.requestedQuantity)) {
      throw ApiError.badRequest('Approved quantity cannot exceed requested quantity');
    }
    const pickupScheduledTime = parseOptionalDate(data.pickupScheduledTime, 'pickupScheduledTime');

    await decrementDonation(donation, quantity);

    const set = {
      status: 'APPROVED',
      approvedQuantity: quantity
    };
    if (pickupScheduledTime) set.pickupScheduledTime = pickupScheduledTime;

    let approved;
    try {
      approved = await DonationRequest.findOneAndUpdate(
        { _id: requestId, status: 'PENDING' },
        { $set: set },
        { new: true }
      );
    } catch (error) {
      await compensateDonation(donation, quantity);
      throw error;
    }
    if (!approved) {
      await compensateDonation(donation, quantity);
      throw invalidTransition('Request is no longer pending');
    }

    await writeAudit(req, {
      actorId: userId,
      actorRole: 'DONOR',
      action: 'REQUEST_APPROVED',
      targetId: approved._id,
      metadata: {
        donationId: String(donation._id),
        approvedQuantity: quantity,
        previousStatus: requestDoc.status
      }
    });
    await notifyOtherParty({
      recipientId: requestDoc.ngoId,
      type: 'REQUEST_APPROVED',
      title: 'Request approved',
      body: `${donation.title}: ${quantity} ${donation.quantityUnit || 'unit(s)'} approved.`,
      requestId: approved._id,
      donationId: donation._id
    });

    return serialize(approved);
  });
}

function rejectRequest(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    if (roleOf(auth) !== 'DONOR') throw ApiError.forbidden('DONOR role required');

    const requestId = ensureObjectId(data.id || data.requestId, 'request id');
    const { requestDoc, donation } = await loadRequestAndDonation(requestId);
    if (!donorOwns(requestDoc, donation, auth, userId)) {
      throw ApiError.forbidden('Only the donation owner can reject this request');
    }
    if (requestDoc.status !== 'PENDING') {
      throw invalidTransition('Only PENDING requests can be rejected', { status: requestDoc.status });
    }

    const reason = data.reason === undefined || data.reason === null ? null : String(data.reason);
    const rejected = await DonationRequest.findOneAndUpdate(
      { _id: requestId, status: 'PENDING' },
      { $set: { status: 'REJECTED', rejectionReason: reason, activeKey: null } },
      { new: true }
    );
    if (!rejected) throw invalidTransition('Request is no longer pending');

    await writeAudit(req, {
      actorId: userId,
      actorRole: 'DONOR',
      action: 'REQUEST_REJECTED',
      targetId: rejected._id,
      note: reason,
      metadata: {
        donationId: String(donation._id),
        previousStatus: requestDoc.status
      }
    });
    await notifyOtherParty({
      recipientId: requestDoc.ngoId,
      type: 'REQUEST_REJECTED',
      title: 'Request rejected',
      body: `${donation.title}: your request was rejected.${reason ? ` Reason: ${reason}` : ''}`,
      requestId: rejected._id,
      donationId: donation._id
    });

    return serialize(rejected);
  });
}

function cancelRequest(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'NGO' && role !== 'DONOR') {
      throw ApiError.forbidden('NGO or DONOR role required');
    }

    const requestId = ensureObjectId(data.id || data.requestId, 'request id');
    const { requestDoc, donation } = await loadRequestAndDonation(requestId);
    const byDonor = donorOwns(requestDoc, donation, auth, userId);
    const byNgo = ngoOwns(requestDoc, auth, userId);
    if (!byDonor && !byNgo) {
      throw ApiError.forbidden('Only the requesting NGO or the donation owner can cancel this request');
    }
    if (!CANCELLABLE_REQUEST_STATUSES.includes(requestDoc.status)) {
      throw invalidTransition('This request cannot be cancelled', { status: requestDoc.status });
    }

    const previousStatus = requestDoc.status;
    const previousActiveKey = requestDoc.activeKey || null;
    const cancelled = await DonationRequest.findOneAndUpdate(
      { _id: requestId, status: { $in: CANCELLABLE_REQUEST_STATUSES } },
      { $set: { status: 'CANCELLED', activeKey: null } },
      { new: true }
    );
    if (!cancelled) throw invalidTransition('Request state changed before cancellation');

    if (ALLOCATED_REQUEST_STATUSES.includes(previousStatus)) {
      const quantity = Number(requestDoc.approvedQuantity || 0);
      if (quantity > 0) {
        try {
          await releaseDonation(donation._id, quantity);
        } catch (error) {
          await DonationRequest.updateOne(
            { _id: requestId },
            { $set: { status: previousStatus, activeKey: previousActiveKey } }
          );
          throw error;
        }
      }
    }

    const reason = data.reason === undefined || data.reason === null ? null : String(data.reason);
    const recipientId = byDonor ? requestDoc.ngoId : donation.donorId || requestDoc.donorId;
    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: 'REQUEST_CANCELLED',
      targetId: cancelled._id,
      note: reason,
      metadata: {
        donationId: String(donation._id),
        previousStatus,
        releasedQuantity: ALLOCATED_REQUEST_STATUSES.includes(previousStatus)
          ? Number(requestDoc.approvedQuantity || 0)
          : 0
      }
    });
    await notifyOtherParty({
      recipientId,
      type: 'REQUEST_CANCELLED',
      title: 'Request cancelled',
      body: `${donation.title}: a request was cancelled.${reason ? ` Reason: ${reason}` : ''}`,
      requestId: cancelled._id,
      donationId: donation._id
    });

    return serialize(cancelled);
  });
}

function getRequestById(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const requestId = ensureObjectId(data.id || data.requestId, 'request id');
    const { requestDoc, donation } = await loadRequestAndDonation(requestId);

    if (!ngoOwns(requestDoc, auth, userId) && !donorOwns(requestDoc, donation, auth, userId)) {
      throw ApiError.forbidden('Not allowed to view this request');
    }

    return serialize(requestDoc);
  });
}

function listMyRequests(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'NGO' && role !== 'DONOR') {
      throw ApiError.forbidden('NGO or DONOR role required');
    }

    const roleContext = data.roleContext ? String(data.roleContext).toLowerCase() : null;
    if (roleContext && roleContext !== role.toLowerCase()) {
      throw ApiError.forbidden('roleContext does not match the authenticated role');
    }

    const { page, pageSize, skip, limit } = parsePagination(data);
    const filter = role === 'NGO' ? { ngoId: userId } : { donorId: userId };
    if (data.status) filter.status = String(data.status);

    const [docs, total] = await Promise.all([
      DonationRequest.find(filter).sort({ createdAt: -1 }).skip(skip).limit(limit),
      DonationRequest.countDocuments(filter)
    ]);

    return paginated(docs.map(serialize), total, page, pageSize);
  });
}

module.exports = {
  submitRequest,
  approveRequest,
  rejectRequest,
  cancelRequest,
  getRequestById,
  getRequest: getRequestById,
  listMyRequests,
  getMyRequests: listMyRequests
};
