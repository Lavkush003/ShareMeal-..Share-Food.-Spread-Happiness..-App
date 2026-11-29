'use strict';

const Complaint = require('../models/Complaint');
const DonationRequest = require('../models/DonationRequest');
const FoodDonation = require('../models/FoodDonation');
const User = require('../models/User');
const ApiError = require('../utils/ApiError');
const { parsePagination, paginated } = require('../utils/http');
const auditService = require('./auditService');
const notificationService = require('./notificationService');
const safetyService = require('./safetyService');

const HOLD_REASONS = ['UNSAFE_FOOD', 'DAMAGED_PACKAGING'];
const REPORTABLE_REQUEST_STATUSES = [
  'APPROVED',
  'PICKUP_SCHEDULED',
  'COLLECTED',
  'DISTRIBUTED',
  'COMPLETED'
];
const OBJECT_ID_PATTERN = /^[a-fA-F0-9]{24}$/;

function withApiError(handler) {
  return (async () => {
    try {
      return await handler();
    } catch (error) {
      if (error instanceof ApiError) throw error;
      if (error?.code === 11000) {
        throw ApiError.conflict('Complaint already exists', { keyPattern: error.keyPattern });
      }
      if (error?.name === 'ValidationError') {
        throw ApiError.badRequest('Complaint validation failed', error.errors);
      }
      if (error?.name === 'CastError') {
        throw ApiError.badRequest('Invalid identifier', { path: error.path, value: String(error.value) });
      }
      throw ApiError.internal('Complaint operation could not be completed');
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

  return {
    data: { ...(first || {}) },
    auth: second || dataOrEmpty(first)?.auth || {},
    req: third || undefined
  };
}

function dataOrEmpty(value) {
  return value && typeof value === 'object' ? value : null;
}

function ensureAuth(auth) {
  const userId = auth?.userId;
  if (!userId) throw ApiError.unauthorized();
  if (auth?.accountStatus === 'SUSPENDED' || auth?.user?.accountStatus === 'SUSPENDED') {
    throw ApiError.forbidden('This account is suspended');
  }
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
  for (const key of ['_id', 'reporterId', 'donationId', 'ngoId', 'requestId']) {
    if (result[key] !== null && result[key] !== undefined) result[key] = String(result[key]);
  }
  if (result._id) result.id = String(result._id);
  delete result._id;
  delete result.__v;
  return result;
}

async function writeAudit(req, { actorId, actorRole, action, targetType, targetId, note, metadata }) {
  await auditService.record({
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

async function notifyRecipients({ complaint, donation }) {
  const notifications = [];
  const summary = `${complaint.reason.replace(/_/g, ' ').toLowerCase()} report received.`;

  if (donation?.donorId) {
    notifications.push({
      recipientId: donation.donorId,
      type: 'SAFETY_REPORT_UPDATE',
      title: 'Safety report submitted',
      body: summary,
      donationId: donation._id
    });
  }

  const admins = await User.find({
    role: 'ADMIN',
    accountStatus: 'ACTIVE',
    deletedAt: { $eq: null }
  })
    .select('_id')
    .lean();

  for (const admin of admins) {
    notifications.push({
      recipientId: admin._id,
      type: 'SAFETY_REPORT_UPDATE',
      title: 'New safety report',
      body: summary,
      donationId: donation?._id || null
    });
  }

  if (notifications.length) await notificationService.createMany(notifications);
}

function createComplaint(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth, req } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    if (roleOf(auth) !== 'NGO') throw ApiError.forbidden('NGO role required');

    const reason = String(data.reason || '').toUpperCase();
    if (!Complaint.COMPLAINT_REASONS.includes(reason)) {
      throw ApiError.badRequest('Invalid complaint reason', { field: 'reason' });
    }

    const description = String(data.description ?? '').trim();
    if (!description) throw ApiError.badRequest('Description must not be blank', { field: 'description' });

    if (!data.donationId && !data.ngoId) {
      throw ApiError.badRequest('donationId or ngoId is required', { field: 'donationId' });
    }
    if (reason !== 'FAKE_NGO_ACCOUNT' && !data.donationId) {
      throw ApiError.badRequest('donationId is required for this reason', { field: 'donationId' });
    }

    let donation = null;
    let ownedRequest = null;
    if (data.donationId) {
      const donationId = ensureObjectId(data.donationId, 'donationId');
      donation = await FoodDonation.findById(donationId).lean();
      if (!donation) throw ApiError.notFound('Donation not found');

      ownedRequest = await DonationRequest.findOne({
        donationId,
        ngoId: userId,
        status: { $in: REPORTABLE_REQUEST_STATUSES }
      })
        .sort({ createdAt: -1 })
        .lean();
      if (!ownedRequest) {
        throw ApiError.forbidden('An approved or later donation request is required for this NGO');
      }
    }

    let targetNgo = null;
    if (data.ngoId) {
      const ngoId = ensureObjectId(data.ngoId, 'ngoId');
      targetNgo = await User.findOne({ _id: ngoId, role: 'NGO' }).lean();
      if (!targetNgo || targetNgo.deletedAt) throw ApiError.notFound('Reported NGO not found');
    }

    let requestId = null;
    if (data.requestId) {
      requestId = ensureObjectId(data.requestId, 'requestId');
      const linkedRequest = await DonationRequest.findById(requestId).lean();
      if (!linkedRequest) throw ApiError.notFound('Donation request not found');
      if (
        String(linkedRequest.ngoId) !== userId ||
        (data.donationId && String(linkedRequest.donationId) !== String(data.donationId))
      ) {
        throw ApiError.forbidden('Only the requesting NGO can reference this donation request');
      }
    } else if (ownedRequest) {
      requestId = String(ownedRequest._id);
    }

    const evidenceRefs = Array.isArray(data.evidenceRefs)
      ? data.evidenceRefs.map((ref) => String(ref)).filter(Boolean)
      : [];

    const created = await Complaint.create({
      reporterId: userId,
      donationId: donation ? donation._id : null,
      ngoId: targetNgo ? targetNgo._id : null,
      requestId,
      reason,
      description,
      evidenceRefs,
      status: 'OPEN',
      resolution: null,
      auditHistory: [
        {
          status: 'OPEN',
          actorId: userId,
          actorRole: 'REPORTER',
          note: 'Report submitted.',
          at: new Date()
        }
      ]
    });

    let heldDonation = null;
    if (HOLD_REASONS.includes(reason) && donation) {
      const previousStatus =
        donation.safetyHold && donation.previousStatusBeforeHold
          ? donation.previousStatusBeforeHold
          : donation.status === 'SAFETY_HOLD'
            ? 'PUBLISHED'
            : donation.status;

      heldDonation = await FoodDonation.findOneAndUpdate(
        { _id: donation._id },
        {
          $set: {
            safetyHold: true,
            safetyHoldReason: description,
            safetyHoldAt: new Date(),
            previousStatusBeforeHold: previousStatus,
            status: 'SAFETY_HOLD'
          }
        },
        { new: true }
      ).lean();
    }

    const assessment = donation
      ? safetyService.evaluateDonation(heldDonation || donation, [created], Date.now())
      : { warnings: [] };
    await writeAudit(req, {
      actorId: userId,
      actorRole: 'NGO',
      action: 'COMPLAINT_SUBMITTED',
      targetType: 'Complaint',
      targetId: created._id,
      note: description,
      metadata: {
        reason,
        donationId: donation ? String(donation._id) : null,
        ngoId: targetNgo ? String(targetNgo._id) : null,
        requestId,
        safetyHold: Boolean(heldDonation),
        safetyWarnings: assessment.warnings.map((item) => item.code)
      }
    });

    if (heldDonation) {
      await writeAudit(req, {
        actorId: userId,
        actorRole: 'NGO',
        action: 'DONATION_SAFETY_HOLD',
        targetType: 'FoodDonation',
        targetId: heldDonation._id,
        note: description,
        metadata: {
          complaintId: String(created._id),
          reason,
          previousStatusBeforeHold: heldDonation.previousStatusBeforeHold
        }
      });
    }

    await notifyRecipients({ complaint: created, donation });
    return serialize(created);
  });
}

function listMyComplaints(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    if (roleOf(auth) !== 'NGO') throw ApiError.forbidden('NGO role required');

    const { page, pageSize, skip, limit } = parsePagination(data);
    const filter = { reporterId: userId };
    if (data.status) filter.status = String(data.status).toUpperCase();
    if (data.reason) filter.reason = String(data.reason).toUpperCase();

    const [items, total] = await Promise.all([
      Complaint.find(filter).sort({ createdAt: -1 }).skip(skip).limit(limit),
      Complaint.countDocuments(filter)
    ]);

    return paginated(items.map(serialize), total, page, pageSize);
  });
}

function getComplaintById(first, second, third, fourth) {
  return withApiError(async () => {
    const { data, auth } = normalize(first, second, third, fourth);
    const userId = ensureAuth(auth);
    const complaintId = ensureObjectId(data.id || data.complaintId, 'complaint id');
    const complaint = await Complaint.findById(complaintId);
    if (!complaint) throw ApiError.notFound('Complaint not found');

    const isReporter = String(complaint.reporterId) === userId;
    const isAdmin = roleOf(auth) === 'ADMIN';
    if (!isReporter && !isAdmin) throw ApiError.forbidden('Not allowed to view this complaint');

    return serialize(complaint);
  });
}

module.exports = {
  createComplaint,
  listMyComplaints,
  getComplaintById,
  getMyComplaints: listMyComplaints,
  getComplaint: getComplaintById
};
