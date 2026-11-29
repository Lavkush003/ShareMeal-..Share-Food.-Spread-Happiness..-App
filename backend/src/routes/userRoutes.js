'use strict';

const express = require('express');

const controller = require('../controllers/userController');
const { authenticate } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const { profileUpdate } = require('../validators/user');

const router = express.Router();

router.put('/me/profile', authenticate, validate(profileUpdate), controller.updateProfile);

module.exports = router;
