'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const supertest = require('supertest');

const {
  setupTestApp,
  teardownTestApp,
  register,
  createDonation,
  verifyNgo
} = require('./helpers/testApp');

test('creates a donation with safety fields and exposes safetyAssessment with warnings', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const donor = await register(agent, 'DONOR');
    const { donation } = await createDonation(agent, donor);

    for (const field of [
      'preparedAt',
      'pickupWindowStart',
      'pickupDeadline',
      'storageConditions',
      'packaging',
      'allergenInformation'
    ]) {
      assert.ok(donation[field], `expected donation.${field}`);
    }
    assert.equal(donation.foodConditionDeclared, true);

    const response = await agent
      .get(`/api/donations/${donation.id}`)
      .set('Authorization', donor.auth)
      .expect(200);

    assert.equal(response.body.id, donation.id);
    assert.ok(response.body.safetyAssessment);
    assert.ok(Array.isArray(response.body.safetyAssessment.warnings));
    assert.equal(typeof response.body.safetyAssessment.ruleSource, 'string');
    assert.equal(typeof response.body.safetyAssessment.ruleVersion, 'string');
  } finally {
    await teardownTestApp();
  }
});

test('GET /donations/:id hides donor contact details from unrelated donors', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const owner = await register(agent, 'DONOR');
    const otherDonor = await register(agent, 'DONOR');
    const { donation } = await createDonation(agent, owner, {
      contactPerson: 'Private Contact',
      contactPhone: '9999999999',
      specialInstructions: 'Call before arriving'
    });

    const response = await agent
      .get(`/api/donations/${donation.id}`)
      .set('Authorization', otherDonor.auth)
      .expect(200);

    assert.equal(response.body.id, donation.id);
    assert.equal(response.body.city ?? response.body.address?.city, 'Bengaluru');
    assert.equal(response.body.address?.line1, undefined);
    assert.equal(response.body.contactPerson, undefined);
    assert.equal(response.body.contactPhone, undefined);
    assert.equal(response.body.specialInstructions, undefined);
    assert.equal(response.body.location, undefined);

    const owned = await agent
      .get(`/api/donations/${donation.id}`)
      .set('Authorization', owner.auth)
      .expect(200);
    assert.equal(owned.body.contactPerson, 'Private Contact');
    assert.equal(owned.body.contactPhone, '9999999999');

    const ngo = await register(agent, 'NGO');
    await verifyNgo(ngo.userId);
    const ngoResponse = await agent
      .get(`/api/donations/${donation.id}`)
      .set('Authorization', ngo.auth)
      .expect(200);
    assert.equal(ngoResponse.body.contactPerson, 'Private Contact');
    assert.equal(ngoResponse.body.contactPhone, '9999999999');
  } finally {
    await teardownTestApp();
  }
});

test('GET /donations/my only returns the authenticated donor\'s donations', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const donorA = await register(agent, 'DONOR');
    const donorB = await register(agent, 'DONOR');
    const { donation: mine } = await createDonation(agent, donorA);
    const { donation: theirs } = await createDonation(agent, donorB);

    const response = await agent
      .get('/api/donations/my')
      .set('Authorization', donorA.auth)
      .expect(200);

    assert.equal(response.body.total, 1);
    assert.deepEqual(
      response.body.items.map((item) => item.id),
      [mine.id]
    );
    assert.ok(!response.body.items.some((item) => item.id === theirs.id));
  } finally {
    await teardownTestApp();
  }
});

test('another donor cannot modify or inspect requests on a donation they do not own', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const owner = await register(agent, 'DONOR');
    const otherDonor = await register(agent, 'DONOR');
    const { donation } = await createDonation(agent, owner);
    const url = `/api/donations/${donation.id}`;

    const responses = [
      await agent.put(url).set('Authorization', otherDonor.auth).send({ quantity: 4 }),
      await agent.delete(url).set('Authorization', otherDonor.auth),
      await agent.patch(`${url}/cancel`).set('Authorization', otherDonor.auth),
      await agent.get(`${url}/requests`).set('Authorization', otherDonor.auth)
    ];

    for (const response of responses) {
      assert.equal(response.status, 403);
      assert.equal(response.body.error.code, 'FORBIDDEN');
    }
  } finally {
    await teardownTestApp();
  }
});

test('PUT updates quantity and recomputes remainingQuantity', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const donor = await register(agent, 'DONOR');
    const { donation } = await createDonation(agent, donor);
    assert.equal(donation.remainingQuantity, 10);

    const response = await agent
      .put(`/api/donations/${donation.id}`)
      .set('Authorization', donor.auth)
      .send({ quantity: 7 })
      .expect(200);

    assert.equal(response.body.quantity, 7);
    assert.equal(response.body.remainingQuantity, 7);

    const fetched = await agent
      .get(`/api/donations/${donation.id}`)
      .set('Authorization', donor.auth)
      .expect(200);
    assert.equal(fetched.body.remainingQuantity, 7);
  } finally {
    await teardownTestApp();
  }
});

test('DELETE and PATCH /cancel change donation status to CANCELLED', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const donor = await register(agent, 'DONOR');
    const { donation: deletedDonation } = await createDonation(agent, donor);
    const { donation: cancelledDonation } = await createDonation(agent, donor);

    const deleted = await agent
      .delete(`/api/donations/${deletedDonation.id}`)
      .set('Authorization', donor.auth)
      .expect(200);
    assert.equal(deleted.body.status, 'CANCELLED');

    const cancelled = await agent
      .patch(`/api/donations/${cancelledDonation.id}/cancel`)
      .set('Authorization', donor.auth)
      .expect(200);
    assert.equal(cancelled.body.status, 'CANCELLED');
    assert.equal(cancelled.body.remainingQuantity, 0);

    for (const id of [deletedDonation.id, cancelledDonation.id]) {
      const fetched = await agent
        .get(`/api/donations/${id}`)
        .set('Authorization', donor.auth)
        .expect(200);
      assert.equal(fetched.body.status, 'CANCELLED');
    }
  } finally {
    await teardownTestApp();
  }
});

test('nearby donations require NGO verification and then return the published donation', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const donor = await register(agent, 'DONOR');
    const ngo = await register(agent, 'NGO');
    const { body, donation } = await createDonation(agent, donor);
    const query = {
      latitude: body.address.latitude,
      longitude: body.address.longitude,
      radiusKm: 25
    };

    const unverified = await agent
      .get('/api/ngos/donations/nearby')
      .query(query)
      .set('Authorization', ngo.auth);
    assert.equal(unverified.status, 403);
    assert.equal(unverified.body.error.code, 'FORBIDDEN');

    await verifyNgo(ngo.userId);

    const verified = await agent
      .get('/api/ngos/donations/nearby')
      .query(query)
      .set('Authorization', ngo.auth)
      .expect(200);
    assert.ok(verified.body.items.some((item) => item.id === donation.id));
  } finally {
    await teardownTestApp();
  }
});

test('GET /config/food-safety returns rule metadata and configured maps', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const response = await agent.get('/api/config/food-safety').expect(200);

    assert.equal(typeof response.body.ruleSource, 'string');
    assert.equal(typeof response.body.ruleVersion, 'string');
    assert.ok(response.body.maxHoursByStorageCondition);
    assert.equal(typeof response.body.maxHoursByStorageCondition, 'object');
    assert.ok(Array.isArray(response.body.blockedStorageTerms));
  } finally {
    await teardownTestApp();
  }
});

test('donation validation rejects missing declaration, bad deadline ordering, and invalid pin code', async () => {
  const { app } = await setupTestApp();
  const agent = supertest(app);

  try {
    const donor = await register(agent, 'DONOR');
    const { body: validBody } = await createDonation(agent, donor);

    const postInvalid = (body, label) =>
      agent
        .post('/api/donations')
        .set('Authorization', donor.auth)
        .set('Idempotency-Key', `invalid-${label}-${Date.now()}-${Math.random()}`)
        .send(body);

    const missingDeclaration = { ...validBody };
    delete missingDeclaration.foodConditionDeclared;

    const badDeadlineOrder = {
      ...validBody,
      pickupWindowStart: new Date(Date.now() + 7_200_000).toISOString(),
      pickupDeadline: new Date(Date.now() + 3_600_000).toISOString()
    };

    const invalidPinCode = {
      ...validBody,
      address: { ...validBody.address, pinCode: '12345' }
    };

    const cases = [
      [missingDeclaration, 'foodConditionDeclared', 'missing-declaration'],
      [badDeadlineOrder, 'pickupDeadline', 'deadline-order'],
      [invalidPinCode, 'address.pinCode', 'pin-code']
    ];

    for (const [body, expectedPath, label] of cases) {
      const response = await postInvalid(body, label);
      assert.equal(response.status, 400, label);
      assert.equal(response.body.error.code, 'VALIDATION_ERROR', label);
      assert.ok(
        response.body.error.details.some((detail) => detail.path === expectedPath),
        `${label}: ${JSON.stringify(response.body)}`
      );
    }
  } finally {
    await teardownTestApp();
  }
});
