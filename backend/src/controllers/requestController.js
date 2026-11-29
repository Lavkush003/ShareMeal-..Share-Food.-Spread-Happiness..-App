'use strict';

const requestService = require('../services/requestService');

function requestBody(req) {
  return req.body || {};
}

function idempotencyKey(req) {
  if (typeof req.get === 'function') return req.get('idempotency-key');
  return req.headers?.['idempotency-key'];
}

async function submitRequest(req, res) {
  const body = requestBody(req);
  const result = await requestService.submitRequest(
    {
      donationId: req.params?.id || body.donationId,
      requestedQuantity: body.requestedQuantity,
      peopleToServe: body.peopleToServe,
      expectedPickupAt: body.expectedPickupAt,
      notes: body.notes,
      idempotencyKey: idempotencyKey(req)
    },
    req.auth,
    req
  );
  return res.status(201).json(result);
}

async function listMyRequests(req, res) {
  const result = await requestService.listMyRequests(req.query || {}, req.auth, req);
  return res.status(200).json(result);
}

async function getRequestById(req, res) {
  const result = await requestService.getRequestById(req.params.id, req.auth, req);
  return res.status(200).json(result);
}

async function approveRequest(req, res) {
  const result = await requestService.approveRequest(req.params.id, requestBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function rejectRequest(req, res) {
  const result = await requestService.rejectRequest(req.params.id, requestBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function cancelRequest(req, res) {
  const result = await requestService.cancelRequest(req.params.id, requestBody(req), req.auth, req);
  return res.status(200).json(result);
}

module.exports = {
  submitRequest,
  listMyRequests,
  getRequestById,
  approveRequest,
  rejectRequest,
  cancelRequest
};
