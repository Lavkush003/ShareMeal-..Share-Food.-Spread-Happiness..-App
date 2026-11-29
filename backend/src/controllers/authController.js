'use strict';

const authService = require('../services/authService');
const { asyncHandler } = require('../utils/http');

const register = asyncHandler(async (req, res) => {
  const result = await authService.register(req.body, req);
  return res.status(201).json(result);
});

const login = asyncHandler(async (req, res) => {
  const result = await authService.login(req.body, req);
  return res.status(200).json(result);
});

const refresh = asyncHandler(async (req, res) => {
  const result = await authService.refresh(req);
  return res.status(200).json(result);
});

const logout = asyncHandler(async (req, res) => {
  const result = await authService.logout(req);
  return res.status(200).json(result);
});

const forgotPassword = asyncHandler(async (req, res) => {
  await authService.forgotPassword(req.body, req);
  return res.status(202).json({ success: true });
});

const resetPassword = asyncHandler(async (req, res) => {
  const result = await authService.resetPassword(req.body, req);
  return res.status(200).json(result);
});

const me = asyncHandler(async (req, res) => {
  const result = await authService.getMe(req);
  return res.status(200).json(result);
});

module.exports = {
  register,
  login,
  refresh,
  logout,
  forgotPassword,
  resetPassword,
  me,
  getMe: me
};
