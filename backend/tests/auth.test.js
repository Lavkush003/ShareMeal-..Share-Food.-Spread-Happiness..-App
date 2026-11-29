'use strict';

const { spawnSync } = require('node:child_process');
const path = require('node:path');
const { after, before, describe, it } = require('node:test');
const assert = require('node:assert/strict');
const bcrypt = require('bcryptjs');
const request = require('supertest');

const { setupTestApp, teardownTestApp, register, address } = require('./helpers/testApp');
const User = require('../src/models/User');
const DonorProfile = require('../src/models/DonorProfile');
const NgoProfile = require('../src/models/NgoProfile');
const RefreshToken = require('../src/models/RefreshToken');
const { sha256 } = require('../src/services/tokenService');

let agent;

function runProductionConfigCheck(overrides = {}) {
  const baseEnv = {
    NODE_ENV: 'production',
    MONGODB_URI: 'mongodb://db.example.com:27017/sharemeal',
    JWT_ACCESS_SECRET: 'a'.repeat(32),
    JWT_REFRESH_SECRET: 'b'.repeat(32),
    CORS_ORIGINS: 'https://app.example.com',
    STORAGE_PROVIDER: 's3',
    FOOD_SAFETY_RULE_SOURCE: 'CONFIGURED',
    FOOD_SAFETY_RULE_VERSION: '1',
    FOOD_SAFETY_MAX_HOURS_JSON: JSON.stringify({ REFRIGERATED: 24 }),
    FOOD_SAFETY_BLOCKED_TERMS_JSON: JSON.stringify(['leftover'])
  };
  return spawnSync(
    process.execPath,
    ['-e', "require('./src/config/env').assertProductionConfiguration()"],
    {
      cwd: path.resolve(__dirname, '..'),
      env: { ...process.env, ...baseEnv, ...overrides },
      encoding: 'utf8'
    }
  );
}

describe('production configuration validation', () => {
  it('accepts complete production configuration', () => {
    const result = runProductionConfigCheck();
    assert.equal(result.status, 0, result.stderr);
  });

  it('rejects default JWT secrets and missing CORS origins', () => {
    const result = runProductionConfigCheck({
      JWT_ACCESS_SECRET: 'dev-access-secret-change-me',
      CORS_ORIGINS: ''
    });
    assert.notEqual(result.status, 0);
    assert.match(result.stderr, /JWT_ACCESS_SECRET/);
    assert.match(result.stderr, /CORS_ORIGINS/);
  });
});

function uniqueEmail(role) {
  return `${role.toLowerCase()}-${Date.now()}-${Math.random().toString(16).slice(2)}@example.com`;
}

function registrationBody(role, overrides = {}) {
  const base = {
    role,
    email: uniqueEmail(role),
    password: 'Password123',
    displayName: role === 'NGO' ? 'Test NGO' : 'Test Donor',
    phone: '9876543210'
  };

  if (role === 'NGO') {
    return {
      ...base,
      ngoName: 'Helping Hands',
      registrationNumber: 'REG-TEST',
      contactPersonName: 'NGO Contact',
      address,
      operatingArea: 'Bengaluru',
      estimatedDistributionCapacity: '250 people',
      ...overrides
    };
  }

  return {
    ...base,
    fullName: 'Test Donor',
    organizationName: 'Test Kitchen',
    category: 'RESTAURANT',
    address,
    ...overrides
  };
}

function assertNoSecrets(response) {
  const serialized = JSON.stringify(response.body);
  assert.equal(serialized.includes('passwordHash'), false, 'response leaked passwordHash');
}

async function registerWithResponse(role, overrides = {}) {
  const body = registrationBody(role, overrides);
  const response = await agent.post('/api/auth/register').send(body);
  assert.equal(response.status, 201, `registration failed: ${JSON.stringify(response.body)}`);
  assertNoSecrets(response);
  assert.ok(response.body.tokens?.accessToken);
  assert.ok(response.body.tokens?.refreshToken);

  return {
    body,
    response,
    userId: response.body.user.id,
    accessToken: response.body.tokens.accessToken,
    refreshToken: response.body.tokens.refreshToken,
    auth: `Bearer ${response.body.tokens.accessToken}`
  };
}

describe('auth API', () => {
  before(async () => {
    const { app } = await setupTestApp();
    agent = request(app);
  });

  after(async () => {
    await teardownTestApp();
  });

  it('hashes passwords and creates role-specific profiles on registration', async () => {
    const donor = await registerWithResponse('DONOR');
    const ngo = await registerWithResponse('NGO');

    const donorUser = await User.findById(donor.userId).select('+passwordHash').lean();
    assert.ok(donorUser, 'donor user was not persisted');
    assert.notEqual(donorUser.passwordHash, donor.body.password);
    assert.match(donorUser.passwordHash, /^\$2[aby]\$\d{2}\$/);
    assert.equal(await bcrypt.compare(donor.body.password, donorUser.passwordHash), true);

    const donorProfile = await DonorProfile.findOne({ userId: donorUser._id }).lean();
    assert.ok(donorProfile, 'donor profile was not created');
    assert.equal(donorProfile.fullName, donor.body.fullName);
    assert.equal(donorProfile.category, donor.body.category);
    assert.equal(String(donorUser.donorProfileId), String(donorProfile._id));

    const ngoUser = await User.findById(ngo.userId).select('+passwordHash').lean();
    assert.ok(ngoUser, 'NGO user was not persisted');
    assert.notEqual(ngoUser.passwordHash, ngo.body.password);
    assert.match(ngoUser.passwordHash, /^\$2[aby]\$\d{2}\$/);
    assert.equal(await bcrypt.compare(ngo.body.password, ngoUser.passwordHash), true);

    const ngoProfile = await NgoProfile.findOne({ userId: ngoUser._id }).lean();
    assert.ok(ngoProfile, 'NGO profile was not created');
    assert.equal(ngoProfile.ngoName, ngo.body.ngoName);
    assert.equal(ngoProfile.operatingArea, ngo.body.operatingArea);
    assert.equal(String(ngoUser.ngoProfileId), String(ngoProfile._id));
  });

  it('returns access and refresh tokens on successful login', async () => {
    const donor = await register(agent, 'DONOR');
    const response = await agent
      .post('/api/auth/login')
      .send({ email: donor.body.email, password: donor.body.password });

    assert.equal(response.status, 200);
    assert.ok(response.body.tokens?.accessToken);
    assert.ok(response.body.tokens?.refreshToken);
    assert.equal(response.body.user.email, donor.body.email);
    assertNoSecrets(response);
  });

  it('rejects an incorrect password with 401', async () => {
    const donor = await register(agent, 'DONOR');
    const response = await agent
      .post('/api/auth/login')
      .send({ email: donor.body.email, password: 'WrongPassword123' });

    assert.equal(response.status, 401);
    assert.equal(response.body.error?.code, 'UNAUTHORIZED');
  });

  it('rejects a suspended account with 403 and a suspension message', async () => {
    const donor = await register(agent, 'DONOR');
    await User.updateOne({ _id: donor.userId }, { $set: { accountStatus: 'SUSPENDED' } });

    const response = await agent
      .post('/api/auth/login')
      .send({ email: donor.body.email, password: donor.body.password });

    assert.equal(response.status, 403);
    assert.equal(response.body.error?.code, 'FORBIDDEN');
    assert.equal(
      response.body.error?.message,
      'This account is suspended. Contact support for details.'
    );
  });

  it('rotates refresh tokens and rejects reuse of the old token', async () => {
    const donor = await register(agent, 'DONOR');

    const rotated = await agent
      .post('/api/auth/refresh')
      .send({ refreshToken: donor.refreshToken });

    assert.equal(rotated.status, 200);
    assert.ok(rotated.body.tokens?.accessToken);
    assert.ok(rotated.body.tokens?.refreshToken);
    assert.notEqual(rotated.body.tokens.refreshToken, donor.refreshToken);
    assertNoSecrets(rotated);

    const reuse = await agent
      .post('/api/auth/refresh')
      .send({ refreshToken: donor.refreshToken });

    assert.equal(reuse.status, 401);
    assert.equal(reuse.body.error?.code, 'UNAUTHORIZED');

    const next = await agent
      .post('/api/auth/refresh')
      .send({ refreshToken: rotated.body.tokens.refreshToken });

    assert.equal(next.status, 401);
    assert.equal(next.body.error?.code, 'UNAUTHORIZED');
  });

  it('revokes the refresh token on logout', async () => {
    const donor = await register(agent, 'DONOR');

    const logout = await agent
      .post('/api/auth/logout')
      .set('Authorization', donor.auth)
      .send({ refreshToken: donor.refreshToken });

    assert.equal(logout.status, 200);
    assert.equal(logout.body.success, true);

    const stored = await RefreshToken.findOne({ tokenHash: sha256(donor.refreshToken) }).lean();
    assert.ok(stored, 'refresh token record was not found');
    assert.ok(stored.revokedAt, 'refresh token was not revoked');

    const refresh = await agent
      .post('/api/auth/refresh')
      .send({ refreshToken: donor.refreshToken });

    assert.equal(refresh.status, 401);
    assert.equal(refresh.body.error?.code, 'UNAUTHORIZED');
  });

  it('returns the authenticated user for /auth/me and rejects missing tokens', async () => {
    const ngo = await register(agent, 'NGO');

    const authorized = await agent.get('/api/auth/me').set('Authorization', ngo.auth);

    assert.equal(authorized.status, 200);
    assert.equal(authorized.body.user?.id, ngo.userId);
    assert.equal(authorized.body.user?.role, 'NGO');
    assert.equal(authorized.body.user?.email, ngo.body.email);
    assert.equal(authorized.body.profile?.ngoName, ngo.body.ngoName);
    assert.equal(authorized.body.verification?.status, 'NOT_SUBMITTED');
    assertNoSecrets(authorized);

    const unauthorized = await agent.get('/api/auth/me');

    assert.equal(unauthorized.status, 401);
    assert.equal(unauthorized.body.error?.code, 'UNAUTHORIZED');
  });

  it('returns 503 UNAVAILABLE when no email provider is configured', async () => {
    const response = await agent
      .post('/api/auth/forgot-password')
      .send({ email: 'donor@example.com' });

    assert.equal(response.status, 503);
    assert.equal(response.body.error?.code, 'UNAVAILABLE');
    assert.match(response.body.error?.message || '', /not configured/i);
  });

  it('rejects weak passwords and invalid emails with 400', async () => {
    const weakPassword = await agent
      .post('/api/auth/register')
      .send(registrationBody('DONOR', { password: 'weakpass' }));

    assert.equal(weakPassword.status, 400);
    assert.equal(weakPassword.body.error?.code, 'VALIDATION_ERROR');
    assert.ok(
      (weakPassword.body.error?.details || []).some((detail) => detail.path === 'password')
    );

    const invalidEmail = await agent
      .post('/api/auth/register')
      .send(registrationBody('DONOR', { email: 'not-an-email' }));

    assert.equal(invalidEmail.status, 400);
    assert.equal(invalidEmail.body.error?.code, 'VALIDATION_ERROR');
    assert.ok((invalidEmail.body.error?.details || []).some((detail) => detail.path === 'email'));
  });

  it('does not allow ADMIN self-registration', async () => {
    const response = await agent
      .post('/api/auth/register')
      .send(registrationBody('DONOR', { role: 'ADMIN' }));

    assert.equal(response.status, 400);
    assert.equal(response.body.error?.code, 'VALIDATION_ERROR');
    const roleIssue = (response.body.error?.details || []).find((detail) => detail.path === 'role');
    assert.ok(roleIssue, 'expected a role validation issue');
    assert.match(roleIssue.message, /Invalid discriminator value/);
  });
});
