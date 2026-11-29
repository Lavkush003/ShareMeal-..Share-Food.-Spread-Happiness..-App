'use strict';

const { after, before, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const request = require('supertest');

const { setupTestApp, teardownTestApp, register, address } = require('./helpers/testApp');
const User = require('../src/models/User');
const DonorProfile = require('../src/models/DonorProfile');
const NgoProfile = require('../src/models/NgoProfile');

let agent;

describe('user profile API', () => {
  before(async () => {
    const { app } = await setupTestApp();
    agent = request(app);
  });

  after(async () => {
    await teardownTestApp();
  });

  it('updates donor account and profile fields', async () => {
    const donor = await register(agent, 'DONOR');
    const response = await agent
      .put('/api/users/me/profile')
      .set('Authorization', donor.auth)
      .send({
        displayName: 'Renamed Donor',
        mobile: '9000000001',
        organizationName: 'Community Kitchen',
        donorCategory: 'CATERER',
        address
      });

    assert.equal(response.status, 200, JSON.stringify(response.body));
    assert.equal(response.body.user.displayName, 'Renamed Donor');

    const user = await User.findById(donor.userId).lean();
    assert.equal(user.displayName, 'Renamed Donor');
    assert.equal(user.phone, '9000000001');

    const profile = await DonorProfile.findOne({ userId: user._id }).lean();
    assert.equal(profile.organizationName, 'Community Kitchen');
    assert.equal(profile.category, 'CATERER');
    assert.equal(profile.address.city, address.city);
  });

  it('updates NGO profile fields and location', async () => {
    const ngo = await register(agent, 'NGO');
    const response = await agent
      .put('/api/users/me/profile')
      .set('Authorization', ngo.auth)
      .send({
        displayName: 'Renamed NGO',
        ngoName: 'Renamed Helping Hands',
        contactPersonName: 'New Contact',
        operatingArea: 'Karnataka',
        estimatedDistributionCapacity: '500 people',
        address
      });

    assert.equal(response.status, 200, JSON.stringify(response.body));

    const profile = await NgoProfile.findOne({ userId: ngo.userId }).lean();
    assert.equal(profile.ngoName, 'Renamed Helping Hands');
    assert.equal(profile.contactPersonName, 'New Contact');
    assert.equal(profile.operatingArea, 'Karnataka');
    assert.equal(profile.estimatedDistributionCapacity, '500 people');
    assert.deepEqual(profile.location.coordinates, [address.longitude, address.latitude]);
  });

  it('rejects an empty profile update', async () => {
    const donor = await register(agent, 'DONOR');
    const response = await agent
      .put('/api/users/me/profile')
      .set('Authorization', donor.auth)
      .send({});

    assert.equal(response.status, 400);
    assert.equal(response.body.error.code, 'VALIDATION_ERROR');
  });
});
