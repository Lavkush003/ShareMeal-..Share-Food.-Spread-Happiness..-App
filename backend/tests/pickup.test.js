'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const supertest = require('supertest');
const mongoose = require('mongoose');
const {
  setupTestApp,
  teardownTestApp,
  register,
  verifyNgo,
  createDonation
} = require('./helpers/testApp');

const Pickup = require('../src/models/Pickup');
const DistributionRecord = require('../src/models/DistributionRecord');
const FoodDonation = require('../src/models/FoodDonation');

let keyCounter = 0;

function uniqueKey(prefix) {
  keyCounter += 1;
  return `${prefix}-${Date.now()}-${keyCounter}-${Math.random().toString(16).slice(2)}`;
}

async function setupPickupTest(t) {
  const { app } = await setupTestApp();
  const agent = supertest(app);
  t.after(teardownTestApp);
  return agent;
}

function assertStatus(response, expected) {
  assert.equal(response.status, expected, `${response.status} ${JSON.stringify(response.body)}`);
}

function pickupTimeFor(donation) {
  const start = Date.parse(donation.body.pickupWindowStart);
  const deadline = Date.parse(donation.body.pickupDeadline);
  const offset = Math.min(3_600_000, Math.floor((deadline - start) / 2));
  return new Date(start + offset).toISOString();
}

async function createVerifiedNgo(agent, overrides = {}) {
  const ngo = await register(agent, 'NGO', overrides);
  await verifyNgo(ngo.userId);
  return ngo;
}

async function flowSetup(agent) {
  const donor = await register(agent, 'DONOR');
  const ngo = await createVerifiedNgo(agent);
  const donationRes = await createDonation(agent, donor, { quantity: 4 });
  const donation = donationRes.donation;

  const submitRes = await agent
    .post('/api/requests')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('request'))
    .send({
      donationId: donation.id,
      requestedQuantity: 3,
      peopleToServe: 3,
      expectedPickupAt: pickupTimeFor(donationRes)
    });
  assertStatus(submitRes, 201);

  const approveRes = await agent
    .patch(`/api/requests/${submitRes.body.id}/approve`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('approve'))
    .send({ approvedQuantity: 3 });
  assertStatus(approveRes, 200);

  return { donor, ngo, donation, request: submitRes.body };
}

test('donor schedules pickup via POST /api/pickups; GET /api/pickups/:id returns status SCHEDULED and history', async (t) => {
  const agent = await setupPickupTest(t);
  const { donor, ngo, request } = await flowSetup(agent);

  const scheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-create'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(scheduleRes, 201);
  assert.equal(scheduleRes.body.status, 'SCHEDULED');
  assert.ok(Array.isArray(scheduleRes.body.history));
  assert.ok(scheduleRes.body.history.length >= 1);

  const getRes = await agent
    .get(`/api/pickups/${scheduleRes.body.id}`)
    .set('Authorization', ngo.auth);
  assertStatus(getRes, 200);
  assert.equal(getRes.body.id, scheduleRes.body.id);
  assert.equal(getRes.body.status, 'SCHEDULED');
  assert.ok(Array.isArray(getRes.body.history));
  assert.ok(getRes.body.history.length >= 1);
});

test('NGO confirms ready with volunteer details; donor confirms ready; status becomes READY; history has 3 events', async (t) => {
  const agent = await setupPickupTest(t);
  const { donor, ngo, request } = await flowSetup(agent);

  const scheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-create'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(scheduleRes, 201);
  const pickupId = scheduleRes.body.id;

  const ngoReadyRes = await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-ngo-ready'))
    .send({
      volunteerName: 'Volunteer One',
      volunteerPhone: '9876543210'
    });
  assertStatus(ngoReadyRes, 200);
  assert.equal(ngoReadyRes.body.status, 'NGO_READY');

  const donorReadyRes = await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-donor-ready'))
    .send({
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(donorReadyRes, 200);
  assert.equal(donorReadyRes.body.status, 'READY');
  assert.ok(Array.isArray(donorReadyRes.body.history));
  assert.equal(donorReadyRes.body.history.length, 3);
});

test('NGO collects via PATCH /api/pickups/:id/collect with actualCollectedQuantity 2; donation remainingQuantity increases by 1 and status is COLLECTED; history records discrepancy', async (t) => {
  const agent = await setupPickupTest(t);
  const { donor, ngo, request, donation } = await flowSetup(agent);

  const scheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-create'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(scheduleRes, 201);
  const pickupId = scheduleRes.body.id;

  const ngoReadyRes = await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-ngo-ready'))
    .send({
      volunteerName: 'Volunteer One',
      volunteerPhone: '9876543210'
    });
  assertStatus(ngoReadyRes, 200);

  const donorReadyRes = await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-donor-ready'))
    .send({
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(donorReadyRes, 200);

  const collectRes = await agent
    .patch(`/api/pickups/${pickupId}/collect`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-collect'))
    .send({
      actualCollectedQuantity: 2,
      discrepancyReason: 'Short packed',
      note: 'Collected partial'
    });
  assertStatus(collectRes, 200);
  assert.equal(collectRes.body.status, 'COLLECTED');
  assert.equal(Number(collectRes.body.actualCollectedQuantity), 2);
  assert.ok(Array.isArray(collectRes.body.history));
  const hasDiscrepancyNote = collectRes.body.history.some(
    (h) => (h.note || '').includes('discrepancy') || (h.note || '').toLowerCase().includes('short')
  );
  assert.ok(hasDiscrepancyNote || collectRes.body.quantityDiscrepancy === 1);

  const donationDoc = await FoodDonation.findById(donation.id).lean();
  assert.ok(donationDoc);
  assert.equal(Number(donationDoc.remainingQuantity), 2);
  assert.equal(donationDoc.status, 'COLLECTED');
});

test('NGO posts /api/distributions with pickupId and received/distributed quantities; DistributionRecord persisted; pickup DISTRIBUTED; donor completes via PATCH /api/pickups/:id/complete', async (t) => {
  const agent = await setupPickupTest(t);
  const { donor, ngo, request } = await flowSetup(agent);

  const scheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-create'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(scheduleRes, 201);
  const pickupId = scheduleRes.body.id;

  await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-ngo-ready'))
    .send({ volunteerName: 'Volunteer One', volunteerPhone: '9876543210' });

  await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-donor-ready'))
    .send({ contactPerson: 'Donor Contact', collectionInstructions: 'Call on arrival' });

  await agent
    .patch(`/api/pickups/${pickupId}/collect`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-collect'))
    .send({ actualCollectedQuantity: 3 });

  const distRes = await agent
    .post('/api/distributions')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('distribution-create'))
    .send({
      pickupId,
      actualReceivedQuantity: 3,
      actualDistributedQuantity: 3,
      beneficiariesServed: 10,
      location: 'Community Hall',
      notes: 'Distributed successfully',
      evidenceRefs: []
    });
  assertStatus(distRes, 201);
  assert.equal(distRes.body.status, 'DISTRIBUTED');
  assert.ok(distRes.body.distribution);
  assert.equal(String(distRes.body.distribution.requestId || distRes.body.distribution.requestId), String(request.id));

  const distDoc = await DistributionRecord.findOne({ requestId: request.id }).lean();
  assert.ok(distDoc);
  assert.equal(Number(distDoc.actualReceivedQuantity), 3);
  assert.equal(Number(distDoc.actualDistributedQuantity), 3);

  const completeRes = await agent
    .patch(`/api/pickups/${pickupId}/complete`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-complete'))
    .send({});
  assertStatus(completeRes, 200);
  assert.equal(completeRes.body.status, 'COMPLETED');
});

test('invalid role/ownership checks: NGO cannot schedule; donor cannot collect; another NGO cannot view pickup', async (t) => {
  const agent = await setupPickupTest(t);
  const { donor, ngo, request } = await flowSetup(agent);

  // NGO cannot schedule (only DONOR can POST /api/pickups)
  const ngoScheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-ngo-schedule'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'X',
      collectionInstructions: 'Y'
    });
  assertStatus(ngoScheduleRes, 403);

  // create pickup as donor
  const scheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-create'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(scheduleRes, 201);
  const pickupId = scheduleRes.body.id;

  // donor cannot collect (only NGO can PATCH /api/pickups/:id/collect)
  const donorCollectRes = await agent
    .patch(`/api/pickups/${pickupId}/collect`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-donor-collect'))
    .send({ actualCollectedQuantity: 1 });
  assertStatus(donorCollectRes, 403);

  // another NGO cannot view pickup
  const otherNgo = await createVerifiedNgo(agent, {
    displayName: 'Other NGO',
    email: `other-ngo-${Date.now()}@example.com`,
    registrationNumber: `REG-OTHER-${Date.now()}`
  });
  const otherViewRes = await agent
    .get(`/api/pickups/${pickupId}`)
    .set('Authorization', otherNgo.auth);
  assertStatus(otherViewRes, 403);
});

test('duplicate distribution returns 409', async (t) => {
  const agent = await setupPickupTest(t);
  const { donor, ngo, request } = await flowSetup(agent);

  const scheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-create'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(scheduleRes, 201);
  const pickupId = scheduleRes.body.id;

  await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-ngo-ready'))
    .send({ volunteerName: 'Volunteer One', volunteerPhone: '9876543210' });

  await agent
    .patch(`/api/pickups/${pickupId}/confirm`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-donor-ready'))
    .send({ contactPerson: 'Donor Contact', collectionInstructions: 'Call on arrival' });

  await agent
    .patch(`/api/pickups/${pickupId}/collect`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-collect'))
    .send({ actualCollectedQuantity: 3 });

  const distBody = {
    pickupId,
    actualReceivedQuantity: 3,
    actualDistributedQuantity: 3,
    beneficiariesServed: 10,
    location: 'Community Hall',
    notes: 'Distributed successfully',
    evidenceRefs: []
  };

  const dist1 = await agent
    .post('/api/distributions')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('distribution-create-1'))
    .send(distBody);
  assertStatus(dist1, 201);

  const dist2 = await agent
    .post('/api/distributions')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('distribution-create-2'))
    .send(distBody);
  assertStatus(dist2, 409);
});

test('records a pickup exception, cancels the request and releases the reserved quantity', async (t) => {
  const agent = await setupPickupTest(t);
  const { donor, ngo, request, donation } = await flowSetup(agent);

  const scheduleRes = await agent
    .post('/api/pickups')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('pickup-create'))
    .send({
      requestId: request.id,
      scheduledAt: new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString(),
      contactPerson: 'Donor Contact',
      collectionInstructions: 'Call on arrival'
    });
  assertStatus(scheduleRes, 201);

  const exceptionRes = await agent
    .patch(`/api/pickups/${scheduleRes.body.id}/exception`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('pickup-exception'))
    .send({ reason: 'DONOR_UNAVAILABLE', note: 'Donor could not be contacted' });
  assertStatus(exceptionRes, 200);
  assert.equal(exceptionRes.body.status, 'DONOR_UNAVAILABLE');
  assert.equal(exceptionRes.body.exceptionReason, 'DONOR_UNAVAILABLE');
  assert.equal(exceptionRes.body.exceptionNote, 'Donor could not be contacted');

  const requestRes = await agent
    .get(`/api/requests/${request.id}`)
    .set('Authorization', ngo.auth);
  assertStatus(requestRes, 200);
  assert.equal(requestRes.body.status, 'CANCELLED');

  const updatedDonation = await FoodDonation.findById(new mongoose.Types.ObjectId(donation.id)).lean();
  assert.equal(updatedDonation.remainingQuantity, 4);
});
