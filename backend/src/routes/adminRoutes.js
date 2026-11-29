'use strict';

const express = require('express');

const adminController = require('../controllers/adminController');
const { authenticate, requireRole } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const adminValidator = require('../validators/admin');
const { asyncHandler } = require('../utils/http');

const router = express.Router();

router.use(authenticate, requireRole('ADMIN'));

function normalizeNgoDecision(req, _res, next) {
  const body = req.body || {};
  req.body = {
    ...body,
    reason: body.reason ?? body.note ?? null
  };
  return next();
}

function normalizeComplaintDecision(req, _res, next) {
  const body = req.body || {};
  const note = body.note ?? body.reason ?? body.resolution;
  req.body = {
    ...body,
    note,
    reason: note
  };
  return next();
}

router.post(
  '/ngos/:userId/approve',
  normalizeNgoDecision,
  validate(adminValidator.verificationDecision),
  asyncHandler(adminController.approveNgo)
);

router.post(
  '/ngos/:userId/reject',
  normalizeNgoDecision,
  validate(adminValidator.moderationDecision),
  asyncHandler(adminController.rejectNgo)
);

router.post(
  '/ngos/:userId/suspend',
  normalizeNgoDecision,
  validate(adminValidator.moderationDecision),
  asyncHandler(adminController.suspendNgo)
);

router.post(
  '/ngos/:userId/under-review',
  normalizeNgoDecision,
  validate(adminValidator.verificationDecision),
  asyncHandler(adminController.markNgoUnderReview)
);

router.post(
  '/complaints/:id/under-review',
  normalizeComplaintDecision,
  validate(adminValidator.moderationDecision),
  asyncHandler(adminController.markComplaintUnderReview)
);

router.post(
  '/complaints/:id/resolve',
  normalizeComplaintDecision,
  validate(adminValidator.moderationDecision),
  asyncHandler(adminController.resolveComplaint)
);

router.post(
  '/complaints/:id/dismiss',
  normalizeComplaintDecision,
  validate(adminValidator.moderationDecision),
  asyncHandler(adminController.dismissComplaint)
);

router.get('/complaints', validate(adminValidator.listQuery, 'query'), asyncHandler(adminController.listComplaints));

router.get('/donations', validate(adminValidator.listQuery, 'query'), asyncHandler(adminController.listDonations));

router.get('/reports', validate(adminValidator.listQuery, 'query'), asyncHandler(adminController.reports));

router.get('/audit-logs', validate(adminValidator.listQuery, 'query'), asyncHandler(adminController.listAuditLogs));

module.exports = router;
