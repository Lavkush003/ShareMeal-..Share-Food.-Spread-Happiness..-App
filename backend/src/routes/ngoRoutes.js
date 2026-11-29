'use strict';

const express = require('express');

const { authenticate, requireRole, requireVerifiedNgo } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const ngoValidator = require('../validators/ngo');
const donationValidator = require('../validators/donation');
const ngoController = require('../controllers/ngoController');
const { asyncHandler } = require('../utils/http');

const router = express.Router();

router.get('/profile', authenticate, requireRole('NGO'), asyncHandler(ngoController.getProfile));

router.put(
  '/profile',
  authenticate,
  requireRole('NGO'),
  validate(ngoValidator.updateNgoProfile),
  asyncHandler(ngoController.updateProfile)
);

router.post(
  '/verification',
  authenticate,
  requireRole('NGO'),
  validate(ngoValidator.submitVerification),
  asyncHandler(ngoController.submitVerification)
);

router.get(
  '/verification-status',
  authenticate,
  requireRole('NGO'),
  asyncHandler(ngoController.getVerificationStatus)
);

router.get(
  '/donations/nearby',
  authenticate,
  requireRole('NGO'),
  requireVerifiedNgo,
  validate(donationValidator.nearbyQuery, 'query'),
  asyncHandler(ngoController.listNearbyDonations)
);

module.exports = router;
