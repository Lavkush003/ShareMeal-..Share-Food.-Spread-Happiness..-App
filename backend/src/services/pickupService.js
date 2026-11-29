'use strict';

const Pickup = require('../models/Pickup');
const DistributionRecord = require('../models/DistributionRecord');
const DonationRequest = require('../models/DonationRequest');
const FoodDonation = require('../models/FoodDonation');
const User = require('../models/User');
const ApiError = require('../utils/ApiError');
const { parsePagination, paginated } = require('../utils/http');
const auditService = require('./auditService');
const notificationService = require('./notificationService');

const OBJECT_ID_PATTERN = /^[a-fA-F0-9]{24}$/;
const SCHEDULABLE_REQUEST_STATUSES = ['APPROVED', 'PICKUP_SCHEDULED'];
const RESCHEDULABLE_PICKUP_STATUSES = ['SCHEDULED', 'NGO_READY', 'DONOR_READY', 'READY'];
const COLLECTABLE_PICKUP_STATUSES = ['READY', 'IN_PROGRESS'];
const COMPLETABLE_PICKUP_STATUSES = ['COLLECTED', 'DISTRIBUTED'];

function conflict(code, message, details) {
  return new ApiError(409, code, message, details);
}

function invalidTransition(message, details) {
  return conflict('INVALID_TRANSITION', message || 'Invalid pickup state transition', details);
}

function withApiError(handler) {
  return (async () => {
    try {
      return await handler();
    } catch (error) {
      if (error instanceof ApiError) throw error;
      if (error?.code === 11000) {
        throw conflict('DUPLICATE_PICKUP', 'Duplicate pickup resource', { keyPattern: error.keyPattern });
      }
      if (error?.name === 'ValidationError') {
        throw ApiError.badRequest('Document validation failed', error.errors);
      }
      if (error?.name === 'CastError') {
        throw ApiError.badRequest('Invalid identifier', { path: error.path, value: String(error.value) });
      }
      throw ApiError.internal('Pickup operation could not be completed');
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

  if (typeof first === 'string' || (first && first._id && !isAuthLike(first))) {
    const id = typeof first === 'string' ? first : String(first._id);
    if (isAuthLike(second)) return { data: { id }, auth: second, req: third };
    return { data: { id, ...(second || {}) }, auth: third || {}, req: fourth };
  }

  const data = { ...(first || {}) };
  return {
    data,
    auth: second || data.auth || {},
    req: third || undefined
  };
}

function ensureAuth(auth) {
  const userId = auth?.userId || auth?.id || auth?.actorId;
  if (!userId) throw ApiError.unauthorized();
  return String(userId);
}

function roleOf(auth) {
  if (auth?.role) return String(auth.role).toUpperCase();
  if (auth?.actorRole) return String(auth.actorRole).toUpperCase();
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

function parsePositiveInteger(value, label) {
  const parsed = Number(value);
  if (!Number.isInteger(parsed) || parsed <= 0) {
    throw ApiError.badRequest(`${label} must be a positive integer`);
  }
  return parsed;
}

function parseOptionalDate(value, label) {
  if (value === undefined || value === null || value === '') return null;
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    throw ApiError.badRequest(`${label} is invalid`, { field: label });
  }
  return parsed;
}

function serialize(value) {
  if (value === null || value === undefined) return value;
  if (Array.isArray(value)) return value.map(serialize);

  const source = typeof value.toObject === 'function' ? value.toObject() : value;
  const result = { ...source };
  for (const key of ['_id', 'requestId', 'donationId', 'donorId', 'ngoId']) {
    if (result[key] !== null && result[key] !== undefined) result[key] = String(result[key]);
  }
  if (result._id) result.id = String(result._id);
  delete result._id;
  delete result.__v;
  if (Array.isArray(result.history)) result.history = result.history.map(serialize);
  return result;
}

async function ensureActiveAccount(auth, userId, role) {
  let user = auth?.user;
  if (!user) user = await User.findById(userId).lean();
  if (!user || user.deletedAt) throw ApiError.unauthorized('Account not found');
  if (user.accountStatus !== 'ACTIVE') throw ApiError.forbidden('Account is suspended');
  if (role && String(user.role).toUpperCase() !== role) {
    throw ApiError.forbidden(`${role} role required`);
  }
  return user;
}

function actorFrom(userId, role, user, auth) {
  return {
    id: userId,
    role,
    name:
      auth?.ngoProfile?.ngoName ||
      auth?.donorProfile?.organizationName ||
      auth?.donorProfile?.fullName ||
      user?.displayName ||
      'ShareMeal user'
  };
}

async function writeAudit(req, { actorId, actorRole, action, targetId, note, metadata }) {
  await auditService.record({
    actorId: String(actorId),
    actorRole,
    action,
    targetType: 'Pickup',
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

function donorOwns(pickup, requestDoc, donation, auth, userId) {
  if (roleOf(auth) !== 'DONOR') return false;
  const ids = [pickup?.donorId, requestDoc?.donorId, donation?.donorId]
    .filter((value) => value !== undefined && value !== null)
    .map(String);
  return ids.length > 0 && ids.every((id) => id === userId);
}

function ngoOwns(pickup, requestDoc, auth, userId) {
  if (roleOf(auth) !== 'NGO') return false;
  const ids = [pickup?.ngoId, requestDoc?.ngoId]
    .filter((value) => value !== undefined && value !== null)
    .map(String);
  return ids.length > 0 && ids.every((id) => id === userId);
}

function historyEvent({ status, stage, actor, note, quantity, at }) {
  return {
    status,
    stage: stage || status,
    actorId: String(actor.id),
    actorRole: actor.role,
    note: note || null,
    quantity: quantity === undefined || quantity === null ? null : quantity,
    at: at || new Date()
  };
}

function transition(pickup, status, actor, options = {}) {
  const at = options.at || new Date();
  pickup.status = status;
  pickup.history = pickup.history || [];
  pickup.history.push(
    historyEvent({
      status,
      stage: options.stage || status,
      actor,
      note: options.note,
      quantity: options.quantity,
      at
    })
  );
  pickup.version = (Number(pickup.version) || 1) + 1;
  return at;
}

async function loadPickupAndContext(pickupId) {
  const pickup = await Pickup.findById(pickupId);
  if (!pickup) throw ApiError.notFound('Pickup not found');
  const requestDoc = await DonationRequest.findById(pickup.requestId);
  if (!requestDoc) throw ApiError.notFound('Donation request not found');
  const donation = await FoodDonation.findById(pickup.donationId);
  if (!donation) throw ApiError.notFound('Donation not found');
  if (String(requestDoc.donationId) !== String(donation._id)) {
    throw invalidTransition('Pickup request and donation do not match');
  }
  return { pickup, requestDoc, donation };
}

async function setRelatedStatuses(requestDoc, donation, status, at, options = {}) {
  requestDoc.status = status;
  if (options.pickupScheduledTime) requestDoc.pickupScheduledTime = options.pickupScheduledTime;
  if (status === 'COMPLETED' && !requestDoc.completedAt) requestDoc.completedAt = at;
  requestDoc.version = (Number(requestDoc.version) || 1) + 1;
  await requestDoc.save();

  donation.status = status;
  donation.version = (Number(donation.version) || 1) + 1;
  await donation.save();
}

async function releaseAllocation(donation, quantity) {
  if (!(quantity > 0)) return 0;
  const current = Number(donation.remainingQuantity) || 0;
  const total = Number(donation.quantity) || current;
  const next = Math.min(total, current + quantity);
  const released = Math.max(0, next - current);
  if (released > 0) donation.remainingQuantity = next;
  return released;
}

function expectedQuantityFor(requestDoc, value) {
  const quantity = parsePositiveInteger(value, 'expectedQuantity');
  const limit = Number(requestDoc.approvedQuantity ?? requestDoc.requestedQuantity);
  if (Number.isFinite(limit) && quantity > limit) {
    throw conflict('QUANTITY_EXCEEDED', 'Expected quantity cannot exceed the approved quantity', {
      expectedQuantity: quantity,
      approvedQuantity: limit
    });
  }
  return quantity;
}

function pickupIdFrom(data, req) {
  return data.id || data.pickupId || data._id || req?.params?.id;
}

function createPickup(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'DONOR') throw ApiError.forbidden('DONOR role required');
    const user = await ensureActiveAccount(auth, userId, role);

    const requestId = ensureObjectId(data.requestId || data.id, 'request id');
    const requestDoc = await DonationRequest.findById(requestId);
    if (!requestDoc) throw ApiError.notFound('Donation request not found');
    const donation = await FoodDonation.findById(requestDoc.donationId);
    if (!donation) throw ApiError.notFound('Donation not found');
    if (!donorOwns(null, requestDoc, donation, auth, userId)) {
      throw ApiError.forbidden('Only the donation owner can schedule this pickup');
    }
    if (!SCHEDULABLE_REQUEST_STATUSES.includes(requestDoc.status)) {
      throw invalidTransition('Only approved requests can be scheduled for pickup', {
        status: requestDoc.status
      });
    }

    const existing = await Pickup.findOne({ requestId });
    if (existing) throw conflict('PICKUP_EXISTS', 'A pickup already exists for this request');

    const scheduledAt = parseOptionalDate(data.scheduledAt, 'scheduledAt');
    if (!scheduledAt) throw ApiError.badRequest('scheduledAt is required');
    const expectedQuantity = expectedQuantityFor(
      requestDoc,
      data.expectedQuantity ?? requestDoc.approvedQuantity ?? requestDoc.requestedQuantity
    );
    const actor = actorFrom(userId, role, user, auth);
    const now = new Date();

    const pickup = await Pickup.create({
      requestId,
      donationId: requestDoc.donationId,
      donorId: requestDoc.donorId,
      ngoId: requestDoc.ngoId,
      scheduledAt,
      contactPerson: data.contactPerson,
      collectionInstructions: data.collectionInstructions,
      volunteerName: data.volunteerName || '',
      volunteerPhone: data.volunteerPhone || '',
      expectedQuantity,
      status: 'SCHEDULED',
      history: [
        historyEvent({
          status: 'SCHEDULED',
          stage: 'PICKUP_SCHEDULED',
          actor,
          note: data.collectionInstructions,
          quantity: expectedQuantity,
          at: now
        })
      ],
      version: 1
    });

    await setRelatedStatuses(requestDoc, donation, 'PICKUP_SCHEDULED', now, {
      pickupScheduledTime: scheduledAt
    });
    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: 'PICKUP_SCHEDULED',
      targetId: pickup._id,
      metadata: {
        requestId,
        donationId: String(donation._id),
        scheduledAt: scheduledAt.toISOString(),
        expectedQuantity
      }
    });
    await notifyOtherParty({
      recipientId: requestDoc.ngoId,
      type: 'PICKUP_SCHEDULED',
      title: 'Pickup scheduled',
      body: `${donation.title}: pickup scheduled for ${scheduledAt.toISOString()}.`,
      requestId: pickup.requestId,
      donationId: pickup.donationId
    });

    return serialize(pickup);
  });
}

function updateSchedule(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'DONOR') throw ApiError.forbidden('DONOR role required');
    await ensureActiveAccount(auth, userId, role);

    const pickupId = ensureObjectId(pickupIdFrom(data, req), 'pickup id');
    const { pickup, requestDoc, donation } = await loadPickupAndContext(pickupId);
    if (!donorOwns(pickup, requestDoc, donation, auth, userId)) {
      throw ApiError.forbidden('Only the donation owner can reschedule this pickup');
    }
    if (!RESCHEDULABLE_PICKUP_STATUSES.includes(pickup.status)) {
      throw invalidTransition('This pickup can no longer be rescheduled', { status: pickup.status });
    }

    const scheduledAt = parseOptionalDate(data.scheduledAt, 'scheduledAt') || new Date(pickup.scheduledAt);
    if (Number.isNaN(scheduledAt.getTime())) throw ApiError.badRequest('scheduledAt is invalid');
    if (data.contactPerson !== undefined) pickup.contactPerson = data.contactPerson;
    if (data.collectionInstructions !== undefined) pickup.collectionInstructions = data.collectionInstructions;
    pickup.scheduledAt = scheduledAt;
    pickup.version = (Number(pickup.version) || 1) + 1;
    await pickup.save();

    requestDoc.pickupScheduledTime = scheduledAt;
    requestDoc.version = (Number(requestDoc.version) || 1) + 1;
    await requestDoc.save();

    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: 'PICKUP_RESCHEDULED',
      targetId: pickup._id,
      metadata: {
        scheduledAt: scheduledAt.toISOString(),
        requestId: String(pickup.requestId)
      }
    });

    return serialize(pickup);
  });
}

function confirmPickup(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'NGO' && role !== 'DONOR') {
      throw ApiError.forbidden('NGO or DONOR role required');
    }
    const user = await ensureActiveAccount(auth, userId, role);
    const actor = actorFrom(userId, role, user, auth);

    const pickupId = ensureObjectId(pickupIdFrom(data, req), 'pickup id');
    const { pickup, requestDoc, donation } = await loadPickupAndContext(pickupId);
    const byNgo = role === 'NGO';
    if (byNgo ? !ngoOwns(pickup, requestDoc, auth, userId) : !donorOwns(pickup, requestDoc, donation, auth, userId)) {
      throw ApiError.forbidden('You do not own this pickup');
    }

    const now = parseOptionalDate(data.readyAt, 'readyAt') || new Date();
    let nextStatus;
    let notificationType;
    let recipientId;
    let notificationTitle;
    let notificationBody;
    let note = data.note || null;

    if (byNgo) {
      if (pickup.ngoReadyAt) {
        throw invalidTransition('NGO readiness has already been confirmed', { status: pickup.status });
      }
      if (!['SCHEDULED', 'DONOR_READY'].includes(pickup.status)) {
        throw invalidTransition('NGO cannot confirm readiness in the current state', { status: pickup.status });
      }
      pickup.volunteerName = data.volunteerName;
      pickup.volunteerPhone = String(data.volunteerPhone);
      pickup.ngoReadyAt = now;
      nextStatus = pickup.donorReadyAt ? 'READY' : 'NGO_READY';
      notificationType = 'PICKUP_NGO_READY';
      recipientId = donation.donorId || requestDoc.donorId;
      notificationTitle = 'NGO ready for pickup';
      notificationBody = `${actor.name} is ready to collect ${donation.title}.`;
      note = note || `Volunteer: ${data.volunteerName}`;
    } else {
      if (pickup.donorReadyAt) {
        throw invalidTransition('Donor readiness has already been confirmed', { status: pickup.status });
      }
      if (!['SCHEDULED', 'NGO_READY'].includes(pickup.status)) {
        throw invalidTransition('Donor cannot confirm readiness in the current state', { status: pickup.status });
      }
      pickup.contactPerson = data.contactPerson;
      pickup.collectionInstructions = data.collectionInstructions;
      pickup.donorReadyAt = now;
      nextStatus = pickup.ngoReadyAt ? 'READY' : 'DONOR_READY';
      notificationType = 'PICKUP_DONOR_READY';
      recipientId = requestDoc.ngoId;
      notificationTitle = 'Ready for collection';
      notificationBody = `${donation.title} is ready for physical collection.`;
      note = note || data.collectionInstructions;
    }

    transition(pickup, nextStatus, actor, { note, stage: nextStatus, at: now });
    await pickup.save();

    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: byNgo ? 'PICKUP_NGO_READY' : 'PICKUP_DONOR_READY',
      targetId: pickup._id,
      note,
      metadata: {
        requestId: String(pickup.requestId),
        status: nextStatus,
        bothReady: Boolean(pickup.ngoReadyAt && pickup.donorReadyAt)
      }
    });
    await notifyOtherParty({
      recipientId,
      type: notificationType,
      title: notificationTitle,
      body: notificationBody,
      requestId: pickup.requestId,
      donationId: pickup.donationId
    });

    return serialize(pickup);
  });
}

function collectPickup(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'NGO') throw ApiError.forbidden('NGO role required');
    const user = await ensureActiveAccount(auth, userId, role);
    const actor = actorFrom(userId, role, user, auth);

    const pickupId = ensureObjectId(pickupIdFrom(data, req), 'pickup id');
    const { pickup, requestDoc, donation } = await loadPickupAndContext(pickupId);
    if (!ngoOwns(pickup, requestDoc, auth, userId)) {
      throw ApiError.forbidden('Only the requesting NGO can confirm collection');
    }
    if (!COLLECTABLE_PICKUP_STATUSES.includes(pickup.status)) {
      throw invalidTransition('Pickup must be ready before collection', { status: pickup.status });
    }
    if (pickup.actualCollectedQuantity !== null && pickup.actualCollectedQuantity !== undefined) {
      throw invalidTransition('Collection has already been confirmed', { status: pickup.status });
    }

    const actualCollectedQuantity = parsePositiveInteger(data.actualCollectedQuantity, 'actualCollectedQuantity');
    const expectedQuantity = Number(pickup.expectedQuantity);
    if (!Number.isInteger(expectedQuantity) || expectedQuantity <= 0) {
      throw conflict('PICKUP_QUANTITY_INVALID', 'Pickup expected quantity is invalid');
    }
    if (actualCollectedQuantity > expectedQuantity) {
      throw conflict('QUANTITY_EXCEEDED', 'Collected quantity cannot exceed the expected quantity', {
        actualCollectedQuantity,
        expectedQuantity
      });
    }

    const discrepancy = expectedQuantity - actualCollectedQuantity;
    const releasedQuantity = await releaseAllocation(donation, discrepancy);
    const collectedAt = parseOptionalDate(data.collectedAt, 'collectedAt') || new Date();
    const discrepancyReason =
      data.discrepancyReason === undefined || data.discrepancyReason === null
        ? null
        : String(data.discrepancyReason).trim() || null;
    const noteParts = [];
    if (discrepancyReason) noteParts.push(discrepancyReason);
    if (data.note) noteParts.push(String(data.note).trim());
    if (discrepancy > 0) noteParts.push(`Quantity discrepancy: ${discrepancy}`);

    pickup.collectedAt = collectedAt;
    pickup.actualCollectedQuantity = actualCollectedQuantity;
    pickup.quantityDiscrepancy = discrepancy;
    pickup.discrepancyReason = discrepancyReason;
    transition(pickup, 'COLLECTED', actor, {
      note: noteParts.join('. ') || null,
      quantity: actualCollectedQuantity,
      at: collectedAt
    });
    await pickup.save();
    await setRelatedStatuses(requestDoc, donation, 'COLLECTED', collectedAt);

    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: 'PICKUP_COLLECTED',
      targetId: pickup._id,
      note: data.note || null,
      metadata: {
        requestId: String(pickup.requestId),
        expectedQuantity,
        actualCollectedQuantity,
        discrepancy,
        releasedQuantity
      }
    });
    await notifyOtherParty({
      recipientId: donation.donorId || requestDoc.donorId,
      type: 'PICKUP_COLLECTED',
      title: 'Food collected',
      body: `${donation.title}: ${actualCollectedQuantity} collected by ${actor.name}.`,
      requestId: pickup.requestId,
      donationId: pickup.donationId
    });

    return serialize(pickup);
  });
}

function createDistribution(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'NGO') throw ApiError.forbidden('NGO role required');
    const user = await ensureActiveAccount(auth, userId, role);
    const actor = actorFrom(userId, role, user, auth);

    const pickupId = ensureObjectId(data.pickupId || pickupIdFrom(data, req), 'pickup id');
    const { pickup, requestDoc, donation } = await loadPickupAndContext(pickupId);
    if (!ngoOwns(pickup, requestDoc, auth, userId)) {
      throw ApiError.forbidden('Only the requesting NGO can record a distribution');
    }
    if (pickup.status !== 'COLLECTED') {
      throw invalidTransition('Distribution requires a COLLECTED pickup', { status: pickup.status });
    }

    const collectedQuantity = Number(pickup.actualCollectedQuantity);
    if (!Number.isFinite(collectedQuantity) || collectedQuantity <= 0) {
      throw conflict('COLLECTION_REQUIRED', 'Collection must be confirmed before distribution');
    }
    const existing = await DistributionRecord.findOne({ requestId: pickup.requestId });
    if (existing) throw conflict('DISTRIBUTION_EXISTS', 'A distribution already exists for this request');

    const actualReceivedQuantity = parsePositiveInteger(data.actualReceivedQuantity, 'actualReceivedQuantity');
    const actualDistributedQuantity = parsePositiveInteger(data.actualDistributedQuantity, 'actualDistributedQuantity');
    const beneficiariesServed = parsePositiveInteger(data.beneficiariesServed, 'beneficiariesServed');
    if (actualReceivedQuantity > collectedQuantity) {
      throw conflict('QUANTITY_EXCEEDED', 'Received quantity cannot exceed the collected quantity', {
        actualReceivedQuantity,
        collectedQuantity
      });
    }
    if (actualDistributedQuantity > actualReceivedQuantity) {
      throw ApiError.badRequest('Distributed quantity cannot exceed received quantity');
    }
    if (typeof data.location !== 'string' || data.location.trim().length < 2) {
      throw ApiError.badRequest('location is required');
    }

    const remainingQuantity = actualReceivedQuantity - actualDistributedQuantity;
    const distributedAt = parseOptionalDate(data.distributedAt, 'distributedAt') || new Date();
    const notes = data.notes === undefined || data.notes === null ? null : String(data.notes).trim() || null;
    const evidenceRefs = Array.isArray(data.evidenceRefs) ? data.evidenceRefs.map(String) : [];

    const distribution = await DistributionRecord.create({
      requestId: pickup.requestId,
      donationId: pickup.donationId,
      ngoId: pickup.ngoId,
      actualReceivedQuantity,
      actualDistributedQuantity,
      beneficiariesServed,
      remainingQuantity,
      location: data.location.trim(),
      notes,
      evidenceRefs,
      distributedAt
    });

    pickup.actualReceivedQuantity = actualReceivedQuantity;
    pickup.actualDistributedQuantity = actualDistributedQuantity;
    pickup.beneficiariesServed = beneficiariesServed;
    pickup.remainingDistributionQuantity = remainingQuantity;
    pickup.distributionLocation = data.location.trim();
    pickup.distributionNotes = notes;
    pickup.evidenceRefs = evidenceRefs;
    pickup.distributionConfirmedAt = distributedAt;
    transition(pickup, 'DISTRIBUTED', actor, {
      note: notes,
      quantity: actualDistributedQuantity,
      stage: 'DISTRIBUTION_CONFIRMED',
      at: distributedAt
    });
    await pickup.save();
    await setRelatedStatuses(requestDoc, donation, 'DISTRIBUTED', distributedAt);

    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: 'DISTRIBUTION_CONFIRMED',
      targetId: distribution._id,
      note: notes,
      metadata: {
        pickupId: String(pickup._id),
        requestId: String(pickup.requestId),
        actualReceivedQuantity,
        actualDistributedQuantity,
        beneficiariesServed,
        remainingQuantity
      }
    });
    await notifyOtherParty({
      recipientId: donation.donorId || requestDoc.donorId,
      type: 'DISTRIBUTION_CONFIRMED',
      title: 'Distribution confirmed',
      body: `${donation.title}: ${actualDistributedQuantity} distributed to ${beneficiariesServed} beneficiaries.`,
      requestId: pickup.requestId,
      donationId: pickup.donationId
    });

    return { ...serialize(pickup), distribution: serialize(distribution) };
  });
}

function completePickup(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'DONOR') throw ApiError.forbidden('DONOR role required');
    const user = await ensureActiveAccount(auth, userId, role);
    const actor = actorFrom(userId, role, user, auth);

    const pickupId = ensureObjectId(pickupIdFrom(data, req), 'pickup id');
    const { pickup, requestDoc, donation } = await loadPickupAndContext(pickupId);
    if (!donorOwns(pickup, requestDoc, donation, auth, userId)) {
      throw ApiError.forbidden('Only the donation owner can complete this pickup');
    }
    if (!COMPLETABLE_PICKUP_STATUSES.includes(pickup.status)) {
      throw invalidTransition('Pickup must be COLLECTED or DISTRIBUTED before completion', {
        status: pickup.status
      });
    }

    const collectedQuantity = Number(pickup.actualCollectedQuantity);
    if (!Number.isFinite(collectedQuantity) || collectedQuantity <= 0) {
      throw conflict('COLLECTION_REQUIRED', 'Collected quantity is required before completion');
    }

    const previousStatus = pickup.status;
    const now = new Date();
    pickup.completedAt = now;
    transition(pickup, 'COMPLETED', actor, {
      note: data.note || null,
      quantity: collectedQuantity,
      stage: 'COMPLETED',
      at: now
    });
    await pickup.save();
    await setRelatedStatuses(requestDoc, donation, 'COMPLETED', now);

    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: 'PICKUP_COMPLETED',
      targetId: pickup._id,
      note: data.note || null,
      metadata: {
        requestId: String(pickup.requestId),
        previousStatus,
        collectedQuantity
      }
    });
    await notifyOtherParty({
      recipientId: requestDoc.ngoId,
      type: 'DONATION_COMPLETED',
      title: 'Donation completed',
      body: `${donation.title} is now marked complete.`,
      requestId: pickup.requestId,
      donationId: pickup.donationId
    });

    return serialize(pickup);
  });
}

function getPickupById(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const pickupId = ensureObjectId(pickupIdFrom(data), 'pickup id');
    const pickup = await Pickup.findById(pickupId);
    if (!pickup) throw ApiError.notFound('Pickup not found');

    const role = roleOf(auth);
    const owned =
      (role === 'DONOR' && String(pickup.donorId) === userId) ||
      (role === 'NGO' && String(pickup.ngoId) === userId);
    if (!owned) throw ApiError.forbidden('Not allowed to view this pickup');

    return serialize(pickup);
  });
}

function listMyPickups(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'NGO' && role !== 'DONOR') {
      throw ApiError.forbidden('NGO or DONOR role required');
    }

    const roleContext = data.roleContext ? String(data.roleContext).toLowerCase() : role.toLowerCase();
    if (!['donor', 'ngo'].includes(roleContext)) {
      throw ApiError.badRequest('Invalid roleContext', { field: 'roleContext' });
    }
    if (roleContext !== role.toLowerCase()) {
      throw ApiError.forbidden('roleContext does not match the authenticated role');
    }

    const { page, pageSize, skip, limit } = parsePagination(data);
    const filter = roleContext === 'donor' ? { donorId: userId } : { ngoId: userId };
    if (data.status) {
      const status = String(data.status).toUpperCase();
      if (!(Pickup.PICKUP_STATUSES || []).includes(status)) {
        throw ApiError.badRequest('Invalid pickup status', { field: 'status' });
      }
      filter.status = status;
    }

    const [docs, total] = await Promise.all([
      Pickup.find(filter).sort({ createdAt: -1, _id: -1 }).skip(skip).limit(limit),
      Pickup.countDocuments(filter)
    ]);

    return paginated(docs.map(serialize), total, page, pageSize);
  });
}

function exceptionStatus(reason) {
  const normalized = String(reason || '').toUpperCase();
  if (normalized === 'MISSED_PICKUP') return 'MISSED';
  if (normalized === 'CANCELLED_PICKUP') return 'CANCELLED';
  if (normalized === 'DONOR_UNAVAILABLE') return 'DONOR_UNAVAILABLE';
  if (normalized === 'NGO_UNABLE_TO_COLLECT') return 'NGO_UNABLE_TO_COLLECT';
  if (normalized === 'SAFETY_REJECTED') return 'SAFETY_REJECTED';
  return 'FAILED';
}

function recordException(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const role = roleOf(auth);
    if (role !== 'NGO' && role !== 'DONOR') {
      throw ApiError.forbidden('NGO or DONOR role required');
    }
    const user = await ensureActiveAccount(auth, userId, role);
    const actor = actorFrom(userId, role, user, auth);

    const pickupId = ensureObjectId(pickupIdFrom(data, req), 'pickup id');
    const { pickup, requestDoc, donation } = await loadPickupAndContext(pickupId);
    const owned = role === 'NGO'
      ? ngoOwns(pickup, requestDoc, auth, userId)
      : donorOwns(pickup, requestDoc, donation, auth, userId);
    if (!owned) throw ApiError.forbidden('You do not own this pickup');
    if (pickup.status === 'COMPLETED') {
      throw invalidTransition('Completed pickup cannot be marked with an exception', {
        status: pickup.status
      });
    }
    if (pickup.exceptionReason) {
      throw conflict('EXCEPTION_RECORDED', 'An exception has already been recorded for this pickup');
    }

    const reason = String(data.reason || '').toUpperCase();
    const status = exceptionStatus(reason);
    const note = data.note === undefined || data.note === null ? null : String(data.note).trim() || null;
    const at = parseOptionalDate(data.at, 'at') || new Date();

    pickup.exceptionReason = reason;
    pickup.exceptionNote = note;
    transition(pickup, status, actor, {
      note: [reason, note].filter(Boolean).join(': '),
      stage: 'EXCEPTION',
      at
    });
    await pickup.save();

    requestDoc.status = 'CANCELLED';
    requestDoc.version = (Number(requestDoc.version) || 1) + 1;
    await requestDoc.save();

    const expectedQuantity = Number(pickup.expectedQuantity) || 0;
    const releasedQuantity = await releaseAllocation(donation, expectedQuantity);
    if (donation.status === 'PICKUP_SCHEDULED' || donation.status === 'COLLECTED') {
      const remaining = Number(donation.remainingQuantity) || 0;
      donation.status = remaining > 0 ? 'PARTIALLY_ALLOCATED' : 'FULLY_ALLOCATED';
    }
    donation.version = (Number(donation.version) || 1) + 1;
    await donation.save();

    await writeAudit(req, {
      actorId: userId,
      actorRole: role,
      action: 'PICKUP_EXCEPTION_RECORDED',
      targetId: pickup._id,
      note,
      metadata: {
        requestId: String(pickup.requestId),
        reason,
        status,
        releasedQuantity
      }
    });
    await notifyOtherParty({
      recipientId: role === 'NGO'
        ? donation.donorId || requestDoc.donorId
        : requestDoc.ngoId,
      type: 'PICKUP_EXCEPTION',
      title: 'Pickup exception reported',
      body: `${donation.title}: pickup marked ${status.replaceAll('_', ' ').toLowerCase()}.`,
      requestId: pickup.requestId,
      donationId: pickup.donationId
    });

    return serialize(pickup);
  });
}

module.exports = {
  createPickup,
  schedulePickup: createPickup,
  updateSchedule,
  confirmPickup,
  collectPickup,
  createDistribution,
  completePickup,
  recordException,
  getPickupById,
  getPickup: getPickupById,
  listMyPickups,
  getMyPickups: listMyPickups
};
