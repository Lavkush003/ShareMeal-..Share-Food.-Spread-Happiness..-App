'use strict';

const donationService = require('../services/donationService');

async function create(req, res) {
  const donation = await donationService.create(req.auth, req.body);
  return res.status(201).json(donation);
}

async function listMine(req, res) {
  const result = await donationService.listMine(req.auth, req.query);
  return res.json(result);
}

async function getById(req, res) {
  const donation = await donationService.getById(req.params.id, req.auth);
  return res.json(donation);
}

async function update(req, res) {
  const donation = await donationService.update(req.params.id, req.auth, req.body);
  return res.json(donation);
}

async function remove(req, res) {
  const donation = await donationService.remove(req.params.id, req.auth);
  return res.json(donation);
}

async function cancel(req, res) {
  const donation = await donationService.cancel(req.params.id, req.auth, req);
  return res.json(donation);
}

async function listRequests(req, res) {
  const result = await donationService.listRequests(req.params.id, req.auth, req.query);
  return res.json(result);
}

module.exports = { create, listMine, getById, update, remove, cancel, listRequests };
