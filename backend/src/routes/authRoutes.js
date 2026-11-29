'use strict';

const express = require('express');

const authController = require('../controllers/authController');
const { authenticate } = require('../middleware/auth');
const { validate } = require('../middleware/validate');
const { auth: authRateLimiter } = require('../middleware/rateLimit');
const {
  registerSchema,
  login,
  refresh,
  forgotPassword,
  resetPassword
} = require('../validators/auth');

const router = express.Router();

router.post('/register', authRateLimiter, validate(registerSchema), authController.register);
router.post('/login', authRateLimiter, validate(login), authController.login);
router.post('/refresh', authRateLimiter, validate(refresh), authController.refresh);
router.post('/logout', authRateLimiter, authenticate, authController.logout);
router.post('/forgot-password', authRateLimiter, validate(forgotPassword), authController.forgotPassword);
router.post('/reset-password', authRateLimiter, validate(resetPassword), authController.resetPassword);
router.get('/me', authRateLimiter, authenticate, authController.me);

module.exports = router;
