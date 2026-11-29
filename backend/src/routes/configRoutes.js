'use strict';

const express = require('express');

const safetyService = require('../services/safetyService');

const router = express.Router();

router.get('/food-safety', (_req, res) => {
  const config = safetyService.config();
  return res.json({
    ...config,
    generatedAt: config.generatedAt || new Date().toISOString()
  });
});

module.exports = router;
