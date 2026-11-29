'use strict';

const adminService = require('../services/adminService');

function decisionBody(req) {
  return req.body || {};
}

async function approveNgo(req, res) {
  const result = await adminService.approveNgo(req.params.userId, decisionBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function rejectNgo(req, res) {
  const result = await adminService.rejectNgo(req.params.userId, decisionBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function suspendNgo(req, res) {
  const result = await adminService.suspendNgo(req.params.userId, decisionBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function markNgoUnderReview(req, res) {
  const result = await adminService.markNgoUnderReview(req.params.userId, decisionBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function markComplaintUnderReview(req, res) {
  const result = await adminService.markComplaintUnderReview(req.params.id, decisionBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function resolveComplaint(req, res) {
  const result = await adminService.resolveComplaint(req.params.id, decisionBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function dismissComplaint(req, res) {
  const result = await adminService.dismissComplaint(req.params.id, decisionBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function listComplaints(req, res) {
  const result = await adminService.listComplaints(req.query || {}, req.auth, req);
  return res.status(200).json(result);
}

async function listDonations(req, res) {
  const result = await adminService.listDonations(req.query || {}, req.auth, req);
  return res.status(200).json(result);
}

async function reports(req, res) {
  const result = await adminService.reports(req.query || {}, req.auth, req);
  return res.status(200).json(result);
}

async function listAuditLogs(req, res) {
  const result = await adminService.listAuditLogs(req.query || {}, req.auth, req);
  return res.status(200).json(result);
}

module.exports = {
  approveNgo,
  rejectNgo,
  suspendNgo,
  markNgoUnderReview,
  markComplaintUnderReview,
  resolveComplaint,
  dismissComplaint,
  listComplaints,
  listDonations,
  reports,
  listAuditLogs
};
