'use strict';

const complaintService = require('../services/complaintService');

function requestBody(req) {
  return req.body || {};
}

function idempotencyKey(req) {
  if (typeof req.get === 'function') return req.get('idempotency-key');
  return req.headers?.['idempotency-key'];
}

async function create(req, res) {
  const result = await complaintService.createComplaint(
    {
      ...requestBody(req),
      idempotencyKey: idempotencyKey(req)
    },
    req.auth,
    req
  );
  return res.status(201).json(result);
}

async function listMy(req, res) {
  const result = await complaintService.listMyComplaints(req.query || {}, req.auth, req);
  return res.status(200).json(result);
}

async function getById(req, res) {
  const result = await complaintService.getComplaintById(req.params.id, req.auth, req);
  return res.status(200).json(result);
}

module.exports = { create, listMy, getById };
