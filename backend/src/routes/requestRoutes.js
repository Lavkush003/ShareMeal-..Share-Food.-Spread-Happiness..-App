'use strict';

const express = require('express');
const controller = require('../controllers/requestController');
const { authenticate, requireRole, requireVerifiedNgo } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const { idempotency } = require('../middleware/idempotency');
const {
  createRequest,
  approveRequest: approveRequestSchema,
  rejectRequest: rejectRequestSchema,
  cancelRequest: cancelRequestSchema,
  requestsQuery
} = require('../validators/request');
const { asyncHandler } = require('../utils/http');

const router = express.Router();

router.use(authenticate);

router.post(
  '/',
  requireVerifiedNgo,
  idempotency,
  validate(createRequest),
  asyncHandler(controller.submitRequest)
);

router.get(
  '/my',
  requireRole('NGO', 'DONOR'),
  validate(requestsQuery, 'query'),
  asyncHandler(controller.listMyRequests)
);

router.get(
  '/:id',
  requireRole('NGO', 'DONOR'),
  asyncHandler(controller.getRequestById)
);

router.patch(
  '/:id/approve',
  requireRole('DONOR'),
  idempotency,
  validate(approveRequestSchema),
  asyncHandler(controller.approveRequest)
);

router.patch(
  '/:id/reject',
  requireRole('DONOR'),
  idempotency,
  validate(rejectRequestSchema),
  asyncHandler(controller.rejectRequest)
);

router.patch(
  '/:id/cancel',
  requireRole('NGO', 'DONOR'),
  idempotency,
  validate(cancelRequestSchema),
  asyncHandler(controller.cancelRequest)
);

const legacyRouter = express.Router();

function legacyDonationId(req, _res, next) {
  req.body = { ...(req.body || {}), donationId: req.params.id };
  return next();
}

legacyRouter.use(authenticate);
legacyRouter.post(
  '/donations/:id/requests',
  requireVerifiedNgo,
  legacyDonationId,
  idempotency,
  validate(createRequest),
  asyncHandler(controller.submitRequest)
);

module.exports = router;
module.exports.legacyRouter = legacyRouter;
