'use strict';

const ngoService = require('../services/ngoService');

async function getProfile(req, res) {
  const profile = await ngoService.getProfile(req.auth);
  return res.json(profile);
}

async function updateProfile(req, res) {
  const profile = await ngoService.updateProfile(req.auth, req.body);
  return res.json(profile);
}

async function submitVerification(req, res) {
  const snapshot = await ngoService.submitVerification(req.auth, req.body, req);
  return res.status(202).json({ ...snapshot, verificationStatus: snapshot.status });
}

async function getVerificationStatus(req, res) {
  const snapshot = await ngoService.getVerificationStatus(req.auth);
  return res.json(snapshot);
}

async function listNearbyDonations(req, res) {
  const result = await ngoService.listNearbyDonations(req.auth, req.query);
  return res.json(result);
}

module.exports = { getProfile, updateProfile, submitVerification, getVerificationStatus, listNearbyDonations };
