'use strict';

const express = require('express');
const pickupController = require('../controllers/pickupController');
const { authenticate, requireRole } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const { idempotency } = require('../middleware/idempotency');
const { distributionInput } = require('../validators/pickup');
const { objectId } = require('../validators/common');
const { asyncHandler } = require('../utils/http');
const ApiError = require('../utils/ApiError');

const router = express.Router();

router.use(authenticate, requireRole('NGO'));

router.post(
  '/',
  idempotency,
  (req, _res, next) => {
    const result = objectId.safeParse(req.body?.pickupId || req.query.pickupId);
    if (!result.success) {
      return next(
        ApiError.badRequest('Request validation failed', [
          { path: 'pickupId', message: 'A valid pickupId is required' }
        ])
      );
    }
    req.pickupId = result.data;
    return next();
  },
  validate(distributionInput),
  (req, _res, next) => {
    req.body = { ...(req.body || {}), pickupId: req.pickupId };
    return next();
  },
  asyncHandler(pickupController.createDistribution)
);

module.exports = router;
