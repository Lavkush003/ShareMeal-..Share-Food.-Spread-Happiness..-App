'use strict';

const AuditLog = require('../models/AuditLog');
const Complaint = require('../models/Complaint');
const FoodDonation = require('../models/FoodDonation');
const NgoProfile = require('../models/NgoProfile');
const User = require('../models/User');
const ApiError = require('../utils/ApiError');
const { parsePagination, paginated } = require('../utils/http');
const auditService = require('./auditService');
const notificationService = require('./notificationService');

const OBJECT_ID_PATTERN = /^[a-fA-F0-9]{24}$/;
const COMPLAINT_ACTIONS = {
  UNDER_REVIEW: 'COMPLAINT_UNDER_REVIEW',
  RESOLVED: 'COMPLAINT_RESOLVED',
  DISMISSED: 'COMPLAINT_DISMISSED'
};

function withApiError(handler) {
  return (async () => {
    try {
      return await handler();
    } catch (error) {
      if (error instanceof ApiError) throw error;
      if (error?.code === 11000) {
        throw ApiError.conflict('Duplicate value', { keyPattern: error.keyPattern });
      }
      if (error?.name === 'ValidationError') {
        throw ApiError.badRequest('Document validation failed', error.errors);
      }
      if (error?.name === 'CastError') {
        throw ApiError.badRequest('Invalid identifier', { path: error.path, value: String(error.value) });
      }
      throw ApiError.internal('Admin operation could not be completed');
    }
  })();
}

function isRequestLike(value) {
  return Boolean(
    value &&
      typeof value === 'object' &&
      ('body' in value || 'params' in value || 'query' in value || 'headers' in value || 'auth' in value)
  );
}

function isAuthLike(value) {
  return Boolean(
    value &&
      typeof value === 'object' &&
      (value.userId || value.role || value.ngoProfile || value.donorProfile)
  );
}

function normalize(first, second, third, fourth) {
  if (isRequestLike(first)) {
    const data = {
      ...(first.body || {}),
      ...(first.params || {}),
      ...(first.query || {})
    };
    return { data, auth: first.auth || second || {}, req: first };
  }

  if (typeof first === 'string') {
    if (isAuthLike(second) && !fourth) {
      return { data: { id: first }, auth: second, req: third };
    }
    return { data: { id: first, ...(second || {}) }, auth: third || {}, req: fourth };
  }

  const data = { ...(first || {}) };
  return { data, auth: second || data.auth || {}, req: third || undefined };
}

function ensureAdmin(auth) {
  const userId = auth?.userId;
  if (!userId) throw ApiError.unauthorized();
  if (String(auth.role || '').toUpperCase() !== 'ADMIN') throw ApiError.forbidden('ADMIN role required');
  if (auth.accountStatus === 'SUSPENDED' || auth.user?.accountStatus === 'SUSPENDED') {
    throw ApiError.forbidden('This account is suspended');
  }
  return String(userId);
}

function ensureObjectId(value, label) {
  if (!OBJECT_ID_PATTERN.test(String(value || ''))) {
    throw ApiError.badRequest(`Invalid ${label}`, { field: label });
  }
  return String(value);
}

function cleanText(value) {
  if (value === undefined || value === null) return null;
  const text = String(value).trim();
  return text || null;
}

function requireReason(data, required) {
  const reason = cleanText(data.reason ?? data.note);
  if (required && (!reason || reason.length < 3)) {
    throw ApiError.badRequest('A reason of at least 3 characters is required', { field: 'reason' });
  }
  return reason;
}

function decisionNote(data) {
  const note = cleanText(data.note ?? data.reason ?? data.resolution);
  if (!note || note.length < 3) {
    throw ApiError.badRequest('A note of at least 3 characters is required', { field: 'note' });
  }
  return note;
}

function serialize(value) {
  if (value === null || value === undefined) return value;
  if (Array.isArray(value)) return value.map(serialize);

  const source = typeof value.toObject === 'function' ? value.toObject() : value;
  const result = { ...source };
  for (const key of [
    '_id',
    'userId',
    'actorId',
    'reporterId',
    'donationId',
    'ngoId',
    'requestId',
    'recipientId'
  ]) {
    if (result[key] !== null && result[key] !== undefined) result[key] = String(result[key]);
  }
  if (result._id) result.id = String(result._id);
  delete result._id;
  delete result.__v;
  delete result.passwordHash;
  return result;
}

async function writeAudit(req, { actorId, actorRole, action, targetType, targetId, note, metadata }) {
  return auditService.record({
    actorId: String(actorId),
    actorRole,
    action,
    targetType,
    targetId: String(targetId),
    note: note || null,
    metadata: metadata || {},
    req: req?.headers ? req : undefined
  });
}

async function findTargetNgo(userId) {
  const id = ensureObjectId(userId, 'userId');
  const user = await User.findById(id).lean();
  if (!user || user.deletedAt || user.role !== 'NGO') throw ApiError.notFound('NGO user not found');
  return user;
}

async function notifyNgo({ userId, type, title, body }) {
  if (!userId) return;
  await notificationService.create({
    recipientId: userId,
    type,
    title,
    body
  });
}

async function decideNgo(first, second, third, fourth, decision) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const adminId = ensureAdmin(auth);
    const target = await findTargetNgo(data.userId || data.id);

    const previous = await NgoProfile.findOne({ userId: target._id }).lean();
    if (!previous) throw ApiError.notFound('NGO profile not found');

    const reason =
      decision.status === 'REJECTED' || decision.status === 'SUSPENDED'
        ? requireReason(data, true)
        : null;
    const reviewedAt = new Date();
    const accountStatus = decision.status === 'SUSPENDED' ? 'SUSPENDED' : 'ACTIVE';
    const profileUpdates = {
      verificationStatus: decision.status,
      accountStatus,
      rejectionReason: reason,
      reviewedAt,
      verificationRejectionReason: reason,
      verificationReviewedAt: reviewedAt
    };

    const profile = await NgoProfile.findOneAndUpdate(
      { userId: target._id },
      { $set: profileUpdates },
      { new: true, strict: false }
    ).lean();

    const user = await User.findByIdAndUpdate(
      target._id,
      { $set: { accountStatus } },
      { new: true }
    ).lean();

    await writeAudit(req, {
      actorId: adminId,
      actorRole: 'ADMIN',
      action: decision.action,
      targetType: 'NgoProfile',
      targetId: profile._id,
      note: reason,
      metadata: {
        userId: String(target._id),
        previousVerificationStatus: previous.verificationStatus,
        verificationStatus: profileUpdates.verificationStatus,
        previousAccountStatus: target.accountStatus,
        accountStatus
      }
    });
    await notifyNgo({
      userId: target._id,
      type: decision.notificationType,
      title: decision.title,
      body: reason ? `${decision.body} Reason: ${reason}` : decision.body
    });

    const profileView = serialize(profile);
    return {
      ...serialize(user),
      ngoProfile: profileView,
      verificationStatus: profileView.verificationStatus,
      verificationRejectionReason: profileView.verificationRejectionReason ?? reason,
      rejectionReason: profileView.rejectionReason ?? reason,
      verificationReviewedAt: profileView.verificationReviewedAt ?? reviewedAt,
      reviewedAt: profileView.reviewedAt ?? reviewedAt
    };
  });
}

function approveNgo(first, second, third, fourth) {
  return decideNgo(first, second, third, fourth, {
    status: 'VERIFIED',
    reasonRequired: false,
    action: 'NGO_VERIFICATION_APPROVED',
    notificationType: 'NGO_VERIFICATION_APPROVED',
    title: 'NGO verification approved',
    body: 'Your NGO verification was approved.'
  });
}

function rejectNgo(first, second, third, fourth) {
  return decideNgo(first, second, third, fourth, {
    status: 'REJECTED',
    reasonRequired: true,
    action: 'NGO_VERIFICATION_REJECTED',
    notificationType: 'NGO_VERIFICATION_REJECTED',
    title: 'NGO verification rejected',
    body: 'Your NGO verification was rejected.'
  });
}

function suspendNgo(first, second, third, fourth) {
  return decideNgo(first, second, third, fourth, {
    status: 'SUSPENDED',
    reasonRequired: true,
    action: 'ACCOUNT_SUSPENDED',
    notificationType: 'ACCOUNT_SUSPENDED',
    title: 'NGO account suspended',
    body: 'Your NGO account was suspended.'
  });
}

function markNgoUnderReview(first, second, third, fourth) {
  return decideNgo(first, second, third, fourth, {
    status: 'UNDER_REVIEW',
    reasonRequired: false,
    action: 'NGO_VERIFICATION_UNDER_REVIEW',
    notificationType: 'NGO_VERIFICATION_UNDER_REVIEW',
    title: 'NGO verification under review',
    body: 'Your NGO verification is under review.'
  });
}

async function releaseSafetyHold(complaint, note, req, adminId) {
  if (!complaint.donationId) return null;
  const donation = await FoodDonation.findById(complaint.donationId).lean();
  if (!donation || !donation.safetyHold) return null;

  const restoreStatus =
    donation.previousStatusBeforeHold && donation.previousStatusBeforeHold !== 'SAFETY_HOLD'
      ? donation.previousStatusBeforeHold
      : 'PUBLISHED';

  const released = await FoodDonation.findOneAndUpdate(
    { _id: donation._id, safetyHold: true },
    {
      $set: {
        safetyHold: false,
        safetyHoldReason: null,
        safetyHoldAt: null,
        previousStatusBeforeHold: null,
        status: restoreStatus
      }
    },
    { new: true }
  ).lean();

  if (!released) return null;

  await writeAudit(req, {
    actorId: adminId,
    actorRole: 'ADMIN',
    action: 'DONATION_SAFETY_HOLD_RELEASED',
    targetType: 'FoodDonation',
    targetId: released._id,
    note,
    metadata: {
      complaintId: String(complaint._id),
      previousStatus: donation.status,
      restoredStatus: restoreStatus
    }
  });

  if (donation.donorId) {
    await notificationService.create({
      recipientId: donation.donorId,
      type: 'SAFETY_REPORT_UPDATE',
      title: 'Safety hold released',
      body: `The safety hold on ${donation.title || 'your donation'} was released.`,
      donationId: donation._id
    });
  }

  return released;
}

function decideComplaint(first, second, third, fourth, nextStatus) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const adminId = ensureAdmin(auth);
    const complaintId = ensureObjectId(data.id || data.complaintId, 'complaint id');
    const note = decisionNote(data);
    const expectedStatus = nextStatus === 'UNDER_REVIEW' ? 'OPEN' : 'UNDER_REVIEW';

    const complaint = await Complaint.findById(complaintId).lean();
    if (!complaint) throw ApiError.notFound('Complaint not found');
    if (complaint.status !== expectedStatus) {
      throw new ApiError(
        409,
        'INVALID_TRANSITION',
        `Only ${expectedStatus} complaints can be moved to ${nextStatus}`,
        { status: complaint.status, expectedStatus, nextStatus }
      );
    }

    const at = new Date();
    const set = { status: nextStatus };
    if (nextStatus === 'RESOLVED' || nextStatus === 'DISMISSED') set.resolution = note;

    const updated = await Complaint.findOneAndUpdate(
      { _id: complaintId, status: expectedStatus },
      {
        $set: set,
        $push: {
          auditHistory: {
            status: nextStatus,
            actorId: adminId,
            actorRole: 'ADMIN',
            note,
            at
          }
        }
      },
      { new: true }
    );
    if (!updated) {
      throw new ApiError(409, 'INVALID_TRANSITION', 'Complaint state changed before the decision');
    }

    let released = null;
    if (nextStatus === 'RESOLVED' || nextStatus === 'DISMISSED') {
      released = await releaseSafetyHold(complaint, note, req, adminId);
    }

    await writeAudit(req, {
      actorId: adminId,
      actorRole: 'ADMIN',
      action: COMPLAINT_ACTIONS[nextStatus],
      targetType: 'Complaint',
      targetId: updated._id,
      note,
      metadata: {
        complaintId: String(complaint._id),
        previousStatus: complaint.status,
        status: nextStatus,
        reason: complaint.reason,
        donationId: complaint.donationId ? String(complaint.donationId) : null,
        safetyHoldReleased: Boolean(released)
      }
    });

    await notificationService.create({
      recipientId: complaint.reporterId,
      type: 'SAFETY_REPORT_UPDATE',
      title: `Complaint ${String(nextStatus).toLowerCase()}`,
      body: `Your complaint is now ${String(nextStatus).toLowerCase()}. ${note}`,
      donationId: complaint.donationId || null
    });

    return serialize(updated);
  });
}

function markComplaintUnderReview(first, second, third, fourth) {
  return decideComplaint(first, second, third, fourth, 'UNDER_REVIEW');
}

function resolveComplaint(first, second, third, fourth) {
  return decideComplaint(first, second, third, fourth, 'RESOLVED');
}

function dismissComplaint(first, second, third, fourth) {
  return decideComplaint(first, second, third, fourth, 'DISMISSED');
}

function listComplaints(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    ensureAdmin(auth);

    const { page, pageSize, skip, limit } = parsePagination(data);
    const filter = {};
    if (data.status) filter.status = String(data.status).toUpperCase();
    if (data.reason) filter.reason = String(data.reason).toUpperCase();
    if (data.donationId) filter.donationId = ensureObjectId(data.donationId, 'donationId');
    if (data.reporterId) filter.reporterId = ensureObjectId(data.reporterId, 'reporterId');

    const [items, total] = await Promise.all([
      Complaint.find(filter).sort({ createdAt: -1 }).skip(skip).limit(limit),
      Complaint.countDocuments(filter)
    ]);
    return paginated(items.map(serialize), total, page, pageSize);
  });
}

function listDonations(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    ensureAdmin(auth);

    const { page, pageSize, skip, limit } = parsePagination(data);
    const filter = {};
    if (data.status) filter.status = String(data.status).toUpperCase();
    if (data.donorId) filter.donorId = ensureObjectId(data.donorId, 'donorId');
    if (data.safetyHold !== undefined && data.safetyHold !== null && data.safetyHold !== '') {
      filter.safetyHold = ['1', 'true', 'yes', 'on'].includes(String(data.safetyHold).toLowerCase());
    }

    const [items, total] = await Promise.all([
      FoodDonation.find(filter).sort({ createdAt: -1 }).skip(skip).limit(limit),
      FoodDonation.countDocuments(filter)
    ]);
    return paginated(items.map(serialize), total, page, pageSize);
  });
}

function countMap(rows) {
  const result = {};
  for (const row of rows) {
    result[String(row._id)] = Number(row.count || 0);
  }
  return result;
}

function totalOf(map) {
  return Object.values(map).reduce((sum, value) => sum + value, 0);
}

function reports(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    ensureAdmin(auth);
    const { page, pageSize } = parsePagination(data);

    const [complaintStatuses, complaintReasons, donationStatuses] = await Promise.all([
      Complaint.aggregate([
        { $group: { _id: { $ifNull: ['$status', 'UNKNOWN'] }, count: { $sum: 1 } } }
      ]),
      Complaint.aggregate([
        { $group: { _id: { $ifNull: ['$reason', 'UNKNOWN'] }, count: { $sum: 1 } } }
      ]),
      FoodDonation.aggregate([
        { $group: { _id: { $ifNull: ['$status', 'UNKNOWN'] }, count: { $sum: 1 } } }
      ])
    ]);

    const complaintsByStatus = countMap(complaintStatuses);
    const complaintsByReason = countMap(complaintReasons);
    const donationsByStatus = countMap(donationStatuses);

    return {
      complaintsByStatus,
      complaintsByReason,
      donationsByStatus,
      statusCounts: complaintsByStatus,
      reasonCounts: complaintsByReason,
      donationStatusCounts: donationsByStatus,
      totalComplaints: totalOf(complaintsByStatus),
      totalDonations: totalOf(donationsByStatus),
      page,
      pageSize
    };
  });
}

function listAuditLogs(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    ensureAdmin(auth);

    const { page, pageSize, skip, limit } = parsePagination(data);
    const filter = {};
    if (data.action) filter.action = String(data.action).toUpperCase();
    if (data.targetType) filter.targetType = String(data.targetType);
    if (data.actorId) filter.actorId = ensureObjectId(data.actorId, 'actorId');
    if (data.targetId) filter.targetId = String(data.targetId);

    const [items, total] = await Promise.all([
      AuditLog.find(filter).sort({ createdAt: -1 }).skip(skip).limit(limit),
      AuditLog.countDocuments(filter)
    ]);
    return paginated(items.map(serialize), total, page, pageSize);
  });
}

module.exports = {
  approveNgo,
  rejectNgo,
  suspendNgo,
  markNgoUnderReview,
  markComplaintUnderReview,
  resolveComplaint,
  dismissComplaint,
  listComplaints,
  listDonations,
  reports,
  listAuditLogs
};
