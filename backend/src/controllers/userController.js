'use strict';

const userService = require('../services/userService');
const { asyncHandler } = require('../utils/http');

const updateProfile = asyncHandler(async (req, res) => {
  const result = await userService.updateProfile(req);
  return res.status(200).json(result);
});

module.exports = { updateProfile };
