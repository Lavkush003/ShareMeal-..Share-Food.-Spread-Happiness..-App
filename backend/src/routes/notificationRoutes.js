'use strict';

const express = require('express');

const { authenticate } = require('../middleware/auth');
const notificationController = require('../controllers/notificationController');
const { asyncHandler } = require('../utils/http');

const router = express.Router();

router.get('/', authenticate, asyncHandler(notificationController.list));

router.post('/read-all', authenticate, asyncHandler(notificationController.markAllRead));

router.patch('/:id/read', authenticate, asyncHandler(notificationController.markRead));

module.exports = router;
