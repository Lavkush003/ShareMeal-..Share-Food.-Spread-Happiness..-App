'use strict';

const pickupService = require('../services/pickupService');

function requestBody(req) {
  return req.body || {};
}

function idempotencyKey(req) {
  if (typeof req.get === 'function') return req.get('idempotency-key');
  return req.headers?.['idempotency-key'];
}

function scheduleData(req) {
  const body = requestBody(req);
  return {
    requestId: req.params?.id || body.requestId,
    scheduledAt: body.scheduledAt,
    contactPerson: body.contactPerson,
    collectionInstructions: body.collectionInstructions,
    expectedQuantity: body.expectedQuantity,
    volunteerName: body.volunteerName,
    volunteerPhone: body.volunteerPhone,
    idempotencyKey: idempotencyKey(req)
  };
}

async function createPickup(req, res) {
  const result = await pickupService.createPickup(scheduleData(req), req.auth, req);
  return res.status(201).json(result);
}

async function listMyPickups(req, res) {
  const result = await pickupService.listMyPickups(req.query || {}, req.auth, req);
  return res.status(200).json(result);
}

async function getPickupById(req, res) {
  const result = await pickupService.getPickupById(req.params.id, req.auth, req);
  return res.status(200).json(result);
}

async function updateSchedule(req, res) {
  const result = await pickupService.updateSchedule(req.params.id, requestBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function confirmPickup(req, res) {
  const result = await pickupService.confirmPickup(req.params.id, requestBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function collectPickup(req, res) {
  const result = await pickupService.collectPickup(req.params.id, requestBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function completePickup(req, res) {
  const result = await pickupService.completePickup(req.params.id, requestBody(req), req.auth, req);
  return res.status(200).json(result);
}

async function recordException(req, res) {
  const result = await pickupService.recordException(
    req.params.id,
    requestBody(req),
    req.auth,
    req
  );
  return res.status(200).json(result);
}

async function createDistribution(req, res) {
  const body = requestBody(req);
  const result = await pickupService.createDistribution(
    {
      ...body,
      pickupId: body.pickupId || req.params?.id || req.query?.pickupId
    },
    req.auth,
    req
  );
  return res.status(201).json(result);
}

module.exports = {
  createPickup,
  schedulePickup: createPickup,
  listMyPickups,
  getMyPickups: listMyPickups,
  getPickupById,
  getPickup: getPickupById,
  updateSchedule,
  confirmPickup,
  collectPickup,
  completePickup,
  recordException,
  createDistribution,
  recordDistribution: createDistribution
};
