'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const bcrypt = require('bcryptjs');

const {
  setupTestApp,
  teardownTestApp,
  register,
  verifyNgo,
  createDonation
} = require('./helpers/testApp');

const AuditLog = require('../src/models/AuditLog');
const Complaint = require('../src/models/Complaint');
const FoodDonation = require('../src/models/FoodDonation');
const NgoProfile = require('../src/models/NgoProfile');
const User = require('../src/models/User');

function key(prefix) {
  return `${prefix}-${randomUUID()}`;
}

async function setupApprovedDonation(agent) {
  const donor = await register(agent, 'DONOR');
  const ngo = await register(agent, 'NGO');
  await verifyNgo(ngo.userId);

  const { donation } = await createDonation(agent, donor);

  const requestResponse = await agent
    .post('/api/requests')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', key('request'))
    .send({
      donationId: donation.id,
      requestedQuantity: 2,
      peopleToServe: 3,
      expectedPickupAt: new Date(Date.now() + 3_600_000).toISOString(),
      notes: 'Approved test request'
    });
  assert.equal(
    requestResponse.status,
    201,
    `request submission failed: ${JSON.stringify(requestResponse.body)}`
  );

  const approvalResponse = await agent
    .patch(`/api/requests/${requestResponse.body.id}/approve`)
    .set('Authorization', donor.auth)
    .set('Idempotency-Key', key('approval'))
    .send({ approvedQuantity: 2 });
  assert.equal(
    approvalResponse.status,
    200,
    `request approval failed: ${JSON.stringify(approvalResponse.body)}`
  );

  return { donor, ngo, donation, request: requestResponse.body };
}

async function submitComplaint(agent, ngo, body) {
  return agent
    .post('/api/complaints')
    .set('Authorization', ngo.auth)
    .set('Idempotency-Key', key('complaint'))
    .send(body);
}

async function createAdmin(agent) {
  const email = `admin-${randomUUID()}@example.com`;
  const password = 'AdminPass123';
  const passwordHash = await bcrypt.hash(password, 10);
  const admin = await User.create({
    email,
    passwordHash,
    role: 'ADMIN',
    displayName: 'Test Admin',
    phone: '9000000000',
    accountStatus: 'ACTIVE'
  });

  const response = await agent.post('/api/auth/login').send({ email, password });
  assert.equal(response.status, 200, `admin login failed: ${JSON.stringify(response.body)}`);

  return {
    id: admin._id.toString(),
    email,
    password,
    accessToken: response.body.tokens.accessToken,
    auth: `Bearer ${response.body.tokens.accessToken}`
  };
}

test('NGO safety complaint opens with reporter audit and holds owned donation', async (t) => {
  const { agent } = await setupTestApp();
  t.after(teardownTestApp);

  const setup = await setupApprovedDonation(agent);
  const response = await submitComplaint(agent, setup.ngo, {
    reason: 'UNSAFE_FOOD',
    description: 'The delivered meals smell spoiled and are unsafe to eat.',
    donationId: setup.donation.id
  });

  assert.equal(response.status, 201, `complaint failed: ${JSON.stringify(response.body)}`);
  assert.equal(response.body.status, 'OPEN');
  assert.equal(response.body.reason, 'UNSAFE_FOOD');
  assert.equal(response.body.reporterId, setup.ngo.userId);

  const complaint = await Complaint.findById(response.body.id).lean();
  assert.ok(complaint);
  assert.equal(complaint.status, 'OPEN');
  assert.equal(complaint.auditHistory.length, 1);
  assert.equal(complaint.auditHistory[0].status, 'OPEN');
  assert.equal(complaint.auditHistory[0].actorRole, 'REPORTER');
  assert.equal(String(complaint.auditHistory[0].actorId), setup.ngo.userId);

  const donation = await FoodDonation.findById(setup.donation.id).lean();
  assert.equal(donation.safetyHold, true);
  assert.equal(donation.status, 'SAFETY_HOLD');

  const complaintAudit = await AuditLog.findOne({
    action: 'COMPLAINT_SUBMITTED',
    targetId: response.body.id
  }).lean();
  assert.ok(complaintAudit);

  const holdAudit = await AuditLog.findOne({
    action: 'DONATION_SAFETY_HOLD',
    targetId: setup.donation.id
  }).lean();
  assert.ok(holdAudit);
});

test('reporter can list and read own complaint while donor is forbidden', async (t) => {
  const { agent } = await setupTestApp();
  t.after(teardownTestApp);

  const setup = await setupApprovedDonation(agent);
  const created = await submitComplaint(agent, setup.ngo, {
    reason: 'UNSAFE_FOOD',
    description: 'The meals show visible mold and must be investigated.',
    donationId: setup.donation.id
  });
  assert.equal(created.status, 201, `complaint failed: ${JSON.stringify(created.body)}`);
  const complaintId = created.body.id;

  const list = await agent.get('/api/complaints/mine').set('Authorization', setup.ngo.auth);
  assert.equal(list.status, 200, `list failed: ${JSON.stringify(list.body)}`);
  assert.equal(list.body.total, 1);
  assert.ok(list.body.items.some((item) => item.id === complaintId));

  const detail = await agent
    .get(`/api/complaints/${complaintId}`)
    .set('Authorization', setup.ngo.auth);
  assert.equal(detail.status, 200, `detail failed: ${JSON.stringify(detail.body)}`);
  assert.equal(detail.body.id, complaintId);

  const forbidden = await agent
    .get(`/api/complaints/${complaintId}`)
    .set('Authorization', setup.donor.auth);
  assert.equal(forbidden.status, 403);
});

test('only admin can review and resolve complaint and release donation safety hold', async (t) => {
  const { agent } = await setupTestApp();
  t.after(teardownTestApp);

  const setup = await setupApprovedDonation(agent);
  const created = await submitComplaint(agent, setup.ngo, {
    reason: 'UNSAFE_FOOD',
    description: 'The food was stored above the safe temperature.',
    donationId: setup.donation.id
  });
  assert.equal(created.status, 201, `complaint failed: ${JSON.stringify(created.body)}`);
  const complaintId = created.body.id;

  const forbiddenResolve = await agent
    .post(`/api/admin/complaints/${complaintId}/resolve`)
    .set('Authorization', setup.ngo.auth)
    .send({ note: 'Trying to resolve without admin access' });
  assert.equal(forbiddenResolve.status, 403);

  const admin = await createAdmin(agent);

  const underReview = await agent
    .post(`/api/admin/complaints/${complaintId}/under-review`)
    .set('Authorization', admin.auth)
    .send({ note: 'Safety team started investigating the report' });
  assert.equal(underReview.status, 200, `under review failed: ${JSON.stringify(underReview.body)}`);
  assert.equal(underReview.body.status, 'UNDER_REVIEW');

  const resolved = await agent
    .post(`/api/admin/complaints/${complaintId}/resolve`)
    .set('Authorization', admin.auth)
    .send({ note: 'Investigation complete and safety hold released' });
  assert.equal(resolved.status, 200, `resolve failed: ${JSON.stringify(resolved.body)}`);
  assert.equal(resolved.body.status, 'RESOLVED');
  assert.equal(resolved.body.resolution, 'Investigation complete and safety hold released');

  const complaint = await Complaint.findById(complaintId).lean();
  assert.equal(complaint.status, 'RESOLVED');
  assert.equal(complaint.auditHistory.at(-1).actorRole, 'ADMIN');
  assert.equal(complaint.auditHistory.at(-1).status, 'RESOLVED');

  const donation = await FoodDonation.findById(setup.donation.id).lean();
  assert.equal(donation.safetyHold, false);
  assert.notEqual(donation.status, 'SAFETY_HOLD');

  for (const action of [
    'COMPLAINT_UNDER_REVIEW',
    'COMPLAINT_RESOLVED',
    'DONATION_SAFETY_HOLD_RELEASED'
  ]) {
    const audit = await AuditLog.findOne({ action, 'metadata.complaintId': complaintId }).lean();
    assert.ok(audit, `missing audit log for ${action}`);
  }
});

test('all seven complaint reasons validate and FAKE_NGO_ACCOUNT requires ngoId', async (t) => {
  const { agent } = await setupTestApp();
  t.after(teardownTestApp);

  const setup = await setupApprovedDonation(agent);
  const targetNgo = await register(agent, 'NGO');
  const reasons = [
    'UNSAFE_FOOD',
    'DAMAGED_PACKAGING',
    'FALSE_DONATION',
    'FAKE_NGO_ACCOUNT',
    'MISSED_COLLECTION',
    'INCORRECT_QUANTITY',
    'INFORMATION_MISUSE'
  ];
  assert.equal(reasons.length, 7);

  for (const reason of reasons) {
    const payload = {
      reason,
      description: `Validation check for ${reason} with enough detail`,
      donationId: setup.donation.id
    };
    if (reason === 'FAKE_NGO_ACCOUNT') payload.ngoId = targetNgo.userId;

    const response = await submitComplaint(agent, setup.ngo, payload);
    assert.equal(response.status, 201, `${reason} failed: ${JSON.stringify(response.body)}`);
    assert.equal(response.body.reason, reason);
  }

  const missingNgoId = await submitComplaint(agent, setup.ngo, {
    reason: 'FAKE_NGO_ACCOUNT',
    description: 'This NGO account appears to be impersonating a charity',
    donationId: setup.donation.id
  });
  assert.equal(missingNgoId.status, 400);
  assert.ok(
    missingNgoId.body.error.details.some((detail) => detail.path === 'ngoId'),
    `expected ngoId validation error: ${JSON.stringify(missingNgoId.body)}`
  );
});

test('admin verification decisions update NGO profile and user with audit logs', async (t) => {
  const { agent } = await setupTestApp();
  t.after(teardownTestApp);

  const admin = await createAdmin(agent);
  const pendingForApproval = await register(agent, 'NGO');
  const pendingForRejection = await register(agent, 'NGO');
  const verifiedForSuspension = await register(agent, 'NGO');
  await verifyNgo(verifiedForSuspension.userId);

  const approved = await agent
    .post(`/api/admin/ngos/${pendingForApproval.userId}/approve`)
    .set('Authorization', admin.auth)
    .send({});
  assert.equal(approved.status, 200, `approve failed: ${JSON.stringify(approved.body)}`);
  assert.equal(approved.body.verificationStatus, 'VERIFIED');
  assert.equal(approved.body.accountStatus, 'ACTIVE');

  let profile = await NgoProfile.findOne({ userId: pendingForApproval.userId }).lean();
  let user = await User.findById(pendingForApproval.userId).lean();
  assert.equal(profile.verificationStatus, 'VERIFIED');
  assert.equal(profile.accountStatus, 'ACTIVE');
  assert.equal(user.accountStatus, 'ACTIVE');

  const rejected = await agent
    .post(`/api/admin/ngos/${pendingForRejection.userId}/reject`)
    .set('Authorization', admin.auth)
    .send({ reason: 'Submitted documents are inconsistent' });
  assert.equal(rejected.status, 200, `reject failed: ${JSON.stringify(rejected.body)}`);
  assert.equal(rejected.body.verificationStatus, 'REJECTED');
  assert.equal(rejected.body.accountStatus, 'ACTIVE');

  profile = await NgoProfile.findOne({ userId: pendingForRejection.userId }).lean();
  user = await User.findById(pendingForRejection.userId).lean();
  assert.equal(profile.verificationStatus, 'REJECTED');
  assert.equal(profile.verificationRejectionReason, 'Submitted documents are inconsistent');
  assert.equal(user.accountStatus, 'ACTIVE');

  const suspended = await agent
    .post(`/api/admin/ngos/${verifiedForSuspension.userId}/suspend`)
    .set('Authorization', admin.auth)
    .send({ reason: 'Confirmed misuse of the NGO account' });
  assert.equal(suspended.status, 200, `suspend failed: ${JSON.stringify(suspended.body)}`);
  assert.equal(suspended.body.verificationStatus, 'SUSPENDED');
  assert.equal(suspended.body.accountStatus, 'SUSPENDED');

  profile = await NgoProfile.findOne({ userId: verifiedForSuspension.userId }).lean();
  user = await User.findById(verifiedForSuspension.userId).lean();
  assert.equal(profile.verificationStatus, 'SUSPENDED');
  assert.equal(profile.accountStatus, 'SUSPENDED');
  assert.equal(user.accountStatus, 'SUSPENDED');

  const auditCases = [
    { action: 'NGO_VERIFICATION_APPROVED', userId: pendingForApproval.userId },
    { action: 'NGO_VERIFICATION_REJECTED', userId: pendingForRejection.userId },
    { action: 'ACCOUNT_SUSPENDED', userId: verifiedForSuspension.userId }
  ];
  for (const auditCase of auditCases) {
    const audit = await AuditLog.findOne({
      action: auditCase.action,
      'metadata.userId': auditCase.userId
    }).lean();
    assert.ok(audit, `missing audit log for ${auditCase.action}`);
    assert.equal(audit.actorRole, 'ADMIN');
    assert.equal(audit.targetType, 'NgoProfile');
  }
});

test('complaint validation rejects blank description and invalid reason', async (t) => {
  const { agent } = await setupTestApp();
  t.after(teardownTestApp);

  const setup = await setupApprovedDonation(agent);

  const blankDescription = await submitComplaint(agent, setup.ngo, {
    reason: 'UNSAFE_FOOD',
    description: '   ',
    donationId: setup.donation.id
  });
  assert.equal(blankDescription.status, 400);
  assert.ok(
    blankDescription.body.error.details.some((detail) => detail.path === 'description'),
    `expected description validation error: ${JSON.stringify(blankDescription.body)}`
  );

  const invalidReason = await submitComplaint(agent, setup.ngo, {
    reason: 'NOT_A_REAL_REASON',
    description: 'This reason is not part of the complaint enum',
    donationId: setup.donation.id
  });
  assert.equal(invalidReason.status, 400);
  assert.ok(
    invalidReason.body.error.details.some((detail) => detail.path === 'reason'),
    `expected reason validation error: ${JSON.stringify(invalidReason.body)}`
  );
});
