'use strict';

process.env.NODE_ENV = 'test';
process.env.RATE_LIMIT_MAX = '10000';
process.env.AUTH_RATE_LIMIT_MAX = '10000';
process.env.JWT_ACCESS_SECRET = 'test-access-secret';
process.env.JWT_REFRESH_SECRET = 'test-refresh-secret';
process.env.EMAIL_PROVIDER = 'none';
process.env.STORAGE_PROVIDER = 'local';
process.env.STORAGE_LOCAL_DIR = './backend/src/uploads/test-storage';

const { MongoMemoryReplSet } = require('mongodb-memory-server');
const mongoose = require('mongoose');
const request = require('supertest');
const { connectDatabase, disconnectDatabase } = require('../../src/config/database');
const { createApp } = require('../../src/app');
const NgoProfile = require('../../src/models/NgoProfile');
const User = require('../../src/models/User');

let replSet;

async function setupTestApp() {
  replSet = await MongoMemoryReplSet.create({
    replSet: { count: 1, storageEngine: 'wiredTiger' },
    binary: { version: '7.0.14' }
  });
  const uri = replSet.getUri('sharemeal_test');
  await connectDatabase(uri, { dbName: 'sharemeal_test' });
  await Promise.all([
    User.init(),
    require('../../src/models/DonorProfile').init(),
    NgoProfile.init(),
    require('../../src/models/FoodDonation').init(),
    require('../../src/models/DonationRequest').init(),
    require('../../src/models/Pickup').init(),
    require('../../src/models/Complaint').init()
  ]);
  return { app: createApp(), agent: request(createApp()) };
}

async function teardownTestApp() {
  await disconnectDatabase();
  if (replSet) await replSet.stop();
  replSet = null;
}

const address = {
  line1: '12 Test Road',
  city: 'Bengaluru',
  state: 'Karnataka',
  pinCode: '560001',
  latitude: 12.9716,
  longitude: 77.5946
};

async function register(agent, role, overrides = {}) {
  const base = {
    role,
    email: `${role.toLowerCase()}-${Date.now()}-${Math.random().toString(16).slice(2)}@example.com`,
    password: 'Password123',
    displayName: role === 'NGO' ? 'Test NGO' : 'Test Donor',
    phone: '9876543210'
  };
  const body =
    role === 'NGO'
      ? {
          ...base,
          ngoName: 'Helping Hands',
          registrationNumber: 'REG-TEST',
          contactPersonName: 'NGO Contact',
          address,
          operatingArea: 'Bengaluru',
          estimatedDistributionCapacity: '250 people',
          ...overrides
        }
      : {
          ...base,
          fullName: 'Test Donor',
          organizationName: 'Test Kitchen',
          category: 'RESTAURANT',
          address,
          ...overrides
        };

  const response = await agent.post('/api/auth/register').send(body);
  if (response.status !== 201) {
    throw new Error(`Registration failed: ${response.status} ${JSON.stringify(response.body)}`);
  }
  return {
    body,
    userId: response.body.user.id,
    accessToken: response.body.tokens.accessToken,
    refreshToken: response.body.tokens.refreshToken,
    auth: `Bearer ${response.body.tokens.accessToken}`
  };
}

async function verifyNgo(userId) {
  await NgoProfile.updateOne(
    { userId: new mongoose.Types.ObjectId(userId) },
    {
      $set: {
        verificationStatus: 'VERIFIED',
        verificationDocumentInfo: 'test document',
        verificationReviewedAt: new Date()
      }
    }
  );
}

async function createDonation(agent, donor, overrides = {}) {
  const now = Date.now();
  const body = {
    title: 'Fresh meals',
    description: 'Freshly cooked vegetarian meals',
    category: 'COOKED_MEAL',
    images: [],
    quantity: 10,
    quantityUnit: 'MEALS',
    customQuantityUnit: null,
    classification: 'VEGETARIAN',
    preparedAt: new Date(now - 3_600_000).toISOString(),
    pickupWindowStart: new Date(now + 1_800_000).toISOString(),
    pickupDeadline: new Date(now + 10_800_000).toISOString(),
    storageConditions: 'Refrigerated',
    packaging: 'Sealed container',
    allergenInformation: 'None declared',
    foodConditionDeclared: true,
    address,
    contactPerson: 'Donor Contact',
    contactPhone: '9876543211',
    specialInstructions: null,
    ...overrides
  };
  const response = await agent
    .post('/api/donations')
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', `donation-${Date.now()}-${Math.random()}`)
    .send(body);
  if (response.status !== 201) {
    throw new Error(`Donation creation failed: ${response.status} ${JSON.stringify(response.body)}`);
  }
  return { body, donation: response.body };
}

module.exports = {
  setupTestApp,
  teardownTestApp,
  register,
  verifyNgo,
  createDonation,
  address
};

