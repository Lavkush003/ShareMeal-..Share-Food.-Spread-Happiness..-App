'use strict';

const express = require('express');

const { authenticate, requireRole } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const donationValidator = require('../validators/donation');
const donationController = require('../controllers/donationController');
const { asyncHandler } = require('../utils/http');

const router = express.Router();

router.post(
  '/',
  authenticate,
  requireRole('DONOR'),
  validate(donationValidator.createDonation),
  asyncHandler(donationController.create)
);

router.get(
  '/my',
  authenticate,
  requireRole('DONOR'),
  validate(donationValidator.myDonationsQuery, 'query'),
  asyncHandler(donationController.listMine)
);

router.get(
  '/:id/requests',
  authenticate,
  requireRole('DONOR'),
  validate(donationValidator.myDonationsQuery, 'query'),
  asyncHandler(donationController.listRequests)
);

router.patch(
  '/:id/cancel',
  authenticate,
  requireRole('DONOR'),
  asyncHandler(donationController.cancel)
);

router.get('/:id', authenticate, asyncHandler(donationController.getById));

router.put(
  '/:id',
  authenticate,
  requireRole('DONOR'),
  validate(donationValidator.updateDonation),
  asyncHandler(donationController.update)
);

router.delete('/:id', authenticate, requireRole('DONOR'), asyncHandler(donationController.remove));

module.exports = router;
