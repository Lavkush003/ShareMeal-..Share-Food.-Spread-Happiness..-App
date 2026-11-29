'use strict';

const express = require('express');

const controller = require('../controllers/pickupController');
const { authenticate, requireRole } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const { idempotency } = require('../middleware/idempotency');
const {
  createPickup,
  schedulePickup,
  ngoReady,
  donorReady,
  confirmCollection,
  distributionInput,
  exception
} = require('../validators/pickup');
const { z, objectId, pagination } = require('../validators/common');
const { asyncHandler } = require('../utils/http');
const ApiError = require('../utils/ApiError');

const router = express.Router();
const legacyRouter = express.Router();

const pickupsQuery = pagination.extend({
  status: z.string().optional(),
  roleContext: z.enum(['donor', 'ngo']).optional()
});

function roleOf(req) {
  if (req.auth?.role) return String(req.auth.role).toUpperCase();
  if (req.auth?.ngoProfile) return 'NGO';
  if (req.auth?.donorProfile) return 'DONOR';
  return null;
}

function validateConfirmation(req, res, next) {
  const schema = roleOf(req) === 'NGO' ? ngoReady : donorReady;
  return validate(schema)(req, res, next);
}

function validateDistribution(req, res, next) {
  const pickupId = req.body?.pickupId;
  return validate(distributionInput)(req, res, (error) => {
    if (error) return next(error);

    const result = objectId.safeParse(pickupId);
    if (!result.success) {
      const details = result.error.issues.map((issue) => ({
        path: ['pickupId', ...issue.path].join('.'),
        message: issue.message
      }));
      return next(ApiError.badRequest('Request validation failed', details));
    }

    req.body = { ...req.body, pickupId: result.data };
    return next();
  });
}

router.use(authenticate);

router.post(
  '/',
  requireRole('DONOR'),
  idempotency,
  validate(createPickup),
  asyncHandler(controller.createPickup)
);

router.get(
  '/my',
  requireRole('NGO', 'DONOR'),
  validate(pickupsQuery, 'query'),
  asyncHandler(controller.listMyPickups)
);

router.get(
  '/:id',
  requireRole('NGO', 'DONOR'),
  asyncHandler(controller.getPickupById)
);

router.patch(
  '/:id/schedule',
  requireRole('DONOR'),
  idempotency,
  validate(schedulePickup),
  asyncHandler(controller.updateSchedule)
);

router.patch(
  '/:id/confirm',
  requireRole('NGO', 'DONOR'),
  idempotency,
  validateConfirmation,
  asyncHandler(controller.confirmPickup)
);

router.patch(
  '/:id/collect',
  requireRole('NGO'),
  idempotency,
  validate(confirmCollection),
  asyncHandler(controller.collectPickup)
);

router.patch(
  '/:id/complete',
  requireRole('DONOR'),
  idempotency,
  asyncHandler(controller.completePickup)
);

router.patch(
  '/:id/exception',
  requireRole('NGO', 'DONOR'),
  idempotency,
  validate(exception),
  asyncHandler(controller.recordException)
);

router.post(
  '/distributions',
  requireRole('NGO'),
  idempotency,
  validateDistribution,
  asyncHandler(controller.createDistribution)
);

function legacyRequestId(req, _res, next) {
  req.body = { ...(req.body || {}), requestId: req.params.id };
  return next();
}

legacyRouter.use(authenticate);
legacyRouter.post(
  '/requests/:id/pickup',
  requireRole('DONOR'),
  legacyRequestId,
  idempotency,
  validate(createPickup),
  asyncHandler(controller.createPickup)
);

module.exports = router;
module.exports.router = router;
module.exports.legacyRouter = legacyRouter;
