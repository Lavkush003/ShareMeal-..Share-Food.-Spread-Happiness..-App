'use strict';

const express = require('express');

const complaintController = require('../controllers/complaintController');
const { authenticate, requireRole } = require('../middleware/auth');
const { idempotency } = require('../middleware/idempotency');
const { validate } = require('../middleware/validate');
const { createComplaint } = require('../validators/complaint');
const { asyncHandler } = require('../utils/http');

const router = express.Router();

router.use(authenticate);

router.post(
  '/',
  requireRole('NGO'),
  idempotency,
  validate(createComplaint),
  asyncHandler(complaintController.create)
);

router.get('/my', requireRole('NGO'), asyncHandler(complaintController.listMy));
router.get('/mine', requireRole('NGO'), asyncHandler(complaintController.listMy));

router.get('/:id', asyncHandler(complaintController.getById));

module.exports = router;
