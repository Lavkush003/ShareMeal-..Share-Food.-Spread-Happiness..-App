'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const supertest = require('supertest');

const {
  setupTestApp,
  teardownTestApp,
  register,
  verifyNgo,
  createDonation
} = require('./helpers/testApp');

let keyCounter = 0;

function uniqueKey(prefix) {
  keyCounter += 1;
  return `${prefix}-${Date.now()}-${keyCounter}-${Math.random().toString(16).slice(2)}`;
}

async function setupRequestTest(t) {
  const { app } = await setupTestApp();
  const agent = supertest(app);
  t.after(teardownTestApp);
  return agent;
}

function assertStatus(response, expected) {
  assert.equal(response.status, expected, `${response.status} ${JSON.stringify(response.body)}`);
}

function donationPayload(donation) {
  return donation.body || donation;
}

function pickupTimeFor(donation) {
  const source = donationPayload(donation);
  const start = Date.parse(source.pickupWindowStart);
  const deadline = Date.parse(source.pickupDeadline);
  const offset = Math.min(3_600_000, Math.floor((deadline - start) / 2));
  return new Date(start + offset).toISOString();
}

function requestBody(donation, overrides = {}) {
  return {
    donationId: donationPayload(donation).id,
    requestedQuantity: 1,
    peopleToServe: 1,
    expectedPickupAt: pickupTimeFor(donation),
    ...overrides
  };
}

async function submitRequest(agent, ngo, donation, options = {}) {
  const { body = {}, key = uniqueKey('request') } = options;
  return agent
    .post('/api/requests')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', key)
    .send(requestBody(donation, body));
}

async function approveRequest(agent, donor, requestId, options = {}) {
  const { body = {}, key = uniqueKey('approve') } = options;
  return agent
    .patch(`/api/requests/${requestId}/approve`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', key)
    .send({ approvedQuantity: 1, ...body });
}

async function getDonation(agent, donor, donationId) {
  const response = await agent
    .get(`/api/donations/${donationId}`)
    .set('Authorization', donor.auth);
  assertStatus(response, 200);
  return response.body;
}

async function createVerifiedNgo(agent, overrides = {}) {
  const ngo = await register(agent, 'NGO', overrides);
  await verifyNgo(ngo.userId);
  return ngo;
}

test('verified NGO submits a request visible to the donor', async (t) => {
  const agent = await setupRequestTest(t);
  const donor = await register(agent, 'DONOR');
  const ngo = await createVerifiedNgo(agent);
  const donation = (await createDonation(agent, donor, { quantity: 5 })).donation;

  const created = await submitRequest(agent, ngo, donation);
  assertStatus(created, 201);
  assert.equal(created.body.status, 'PENDING');
  assert.equal(created.body.donationId, donation.id);

  const donationRequests = await agent
    .get(`/api/donations/${donation.id}/requests`)
    .set('Authorization', donor.auth);
  assertStatus(donationRequests, 200);
  assert.equal(donationRequests.body.total, 1);
  assert.equal(donationRequests.body.items[0].id, created.body.id);

  const myRequests = await agent.get('/api/requests/my').set('Authorization', donor.auth);
  assertStatus(myRequests, 200);
  assert.equal(myRequests.body.total, 1);
  assert.equal(myRequests.body.items[0].id, created.body.id);
});

test('unverified NGO cannot submit requests or browse nearby donations', async (t) => {
  const agent = await setupRequestTest(t);
  const donor = await register(agent, 'DONOR');
  const ngo = await register(agent, 'NGO');
  const donation = (await createDonation(agent, donor)).donation;

  const submitted = await submitRequest(agent, ngo, donation);
  assertStatus(submitted, 403);
  assert.equal(submitted.body.error.code, 'FORBIDDEN');

  const nearby = await agent
    .get('/api/ngos/donations/nearby')
    .set('Authorization', ngo.auth);
  assertStatus(nearby, 403);
  assert.equal(nearby.body.error.code, 'FORBIDDEN');
});

test('approval allocates quantity once and rejects invalid transitions', async (t) => {
  const agent = await setupRequestTest(t);
  const donor = await register(agent, 'DONOR');
  const ngo = await createVerifiedNgo(agent);
  const donation = (await createDonation(agent, donor, { quantity: 5 })).donation;

  const submitted = await submitRequest(agent, ngo, donation, {
    body: { requestedQuantity: 2, peopleToServe: 4 }
  });
  assertStatus(submitted, 201);

  const approved = await approveRequest(agent, donor, submitted.body.id, {
    body: { approvedQuantity: 2 }
  });
  assertStatus(approved, 200);
  assert.equal(approved.body.status, 'APPROVED');
  assert.equal(approved.body.approvedQuantity, 2);

  const afterApproval = await getDonation(agent, donor, donation.id);
  assert.equal(Number(afterApproval.remainingQuantity), 3);

  const secondApproval = await approveRequest(agent, donor, submitted.body.id, {
    body: { approvedQuantity: 2 }
  });
  assertStatus(secondApproval, 409);
  assert.equal(secondApproval.body.error.code, 'INVALID_TRANSITION');

  const invalidReject = await agent
    .patch(`/api/requests/${submitted.body.id}/reject`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', uniqueKey('reject'))
    .send({ reason: 'too late' });
  assertStatus(invalidReject, 409);
  assert.equal(invalidReject.body.error.code, 'INVALID_TRANSITION');

  const unchanged = await getDonation(agent, donor, donation.id);
  assert.equal(Number(unchanged.remainingQuantity), 3);
});

test('cancelling an approved request releases quantity and active duplicates are blocked', async (t) => {
  const agent = await setupRequestTest(t);
  const donor = await register(agent, 'DONOR');
  const ngo = await createVerifiedNgo(agent);
  const donation = (await createDonation(agent, donor, { quantity: 5 })).donation;

  const submitted = await submitRequest(agent, ngo, donation, {
    body: { requestedQuantity: 2 }
  });
  assertStatus(submitted, 201);

  const approved = await approveRequest(agent, donor, submitted.body.id, {
    body: { approvedQuantity: 2 }
  });
  assertStatus(approved, 200);

  const afterApproval = await getDonation(agent, donor, donation.id);
  assert.equal(Number(afterApproval.remainingQuantity), 3);

  const duplicate = await submitRequest(agent, ngo, donation, {
    body: { requestedQuantity: 1 }
  });
  assertStatus(duplicate, 409);
  assert.equal(duplicate.body.error.code, 'DUPLICATE_REQUEST');

  const cancelled = await agent
    .patch(`/api/requests/${submitted.body.id}/cancel`)
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', uniqueKey('cancel'))
    .send({ reason: 'no longer needed' });
  assertStatus(cancelled, 200);
  assert.equal(cancelled.body.status, 'CANCELLED');

  const afterCancel = await getDonation(agent, donor, donation.id);
  assert.equal(Number(afterCancel.remainingQuantity), 5);
});

test('parallel approvals allocate exactly the remaining quantity without going negative', async (t) => {
  const agent = await setupRequestTest(t);
  const donor = await register(agent, 'DONOR');
  const donation = (await createDonation(agent, donor, { quantity: 3 })).donation;

  const ngos = await Promise.all(
    Array.from({ length: 5 }, (_, index) =>
      register(agent, 'NGO', {
        displayName: `Concurrent NGO ${index}`,
        registrationNumber: `REG-CONCURRENT-${index}`
      })
    )
  );
  await Promise.all(ngos.map((ngo) => verifyNgo(ngo.userId)));

  const submissions = await Promise.all(ngos.map((ngo) => submitRequest(agent, ngo, donation)));
  assert.deepEqual(
    submissions.map((response) => response.status),
    [201, 201, 201, 201, 201]
  );

  const requestIds = submissions.map((response) => response.body.id);
  assert.equal(new Set(requestIds).size, 5);
  assert.ok(requestIds.every((id) => /^[a-f0-9]{24}$/.test(id)));

  const approvals = await Promise.all(
    requestIds.map((requestId) => approveRequest(agent, donor, requestId))
  );
  const statuses = approvals.map((response) => response.status).sort((a, b) => a - b);
  assert.deepEqual(statuses, [200, 200, 200, 409, 409]);
  assert.equal(approvals.filter((response) => response.status === 200).length, 3);
  assert.equal(approvals.filter((response) => response.status === 409).length, 2);
  assert.ok(
    approvals
      .filter((response) => response.status === 409)
      .every((response) => Boolean(response.body.error))
  );

  const finalDonation = await getDonation(agent, donor, donation.id);
  assert.equal(Number(finalDonation.remainingQuantity), 0);
  assert.ok(Number(finalDonation.remainingQuantity) >= 0);
  assert.equal(finalDonation.status, 'FULLY_ALLOCATED');
});

test('request quantity validation rejects invalid and excessive amounts', async (t) => {
  const agent = await setupRequestTest(t);
  const donor = await register(agent, 'DONOR');
  const ngo = await createVerifiedNgo(agent);
  const donation = (await createDonation(agent, donor, { quantity: 5 })).donation;

  const negative = await submitRequest(agent, ngo, donation, {
    body: { requestedQuantity: -1 }
  });
  assertStatus(negative, 400);
  assert.equal(negative.body.error.code, 'VALIDATION_ERROR');

  const zero = await submitRequest(agent, ngo, donation, {
    body: { requestedQuantity: 0 }
  });
  assertStatus(zero, 400);
  assert.equal(zero.body.error.code, 'VALIDATION_ERROR');

  const excessive = await submitRequest(agent, ngo, donation, {
    body: { requestedQuantity: 6 }
  });
  assertStatus(excessive, 409);
  assert.equal(excessive.body.error.code, 'QUANTITY_EXCEEDED');

  const unchanged = await getDonation(agent, donor, donation.id);
  assert.equal(Number(unchanged.remainingQuantity), 5);
});
