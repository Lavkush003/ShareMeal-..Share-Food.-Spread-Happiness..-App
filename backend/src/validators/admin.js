'use strict';

const { z, pagination } = require('./common');

const verificationDecision = z.object({
  reason: z.string().min(3).max(500).optional().nullable()
});

const moderationDecision = z.object({
  reason: z.string().min(3).max(500),
  accountStatus: z.enum(['ACTIVE', 'SUSPENDED']).optional()
});

const safetyHold = z.object({ reason: z.string().min(3).max(500) });
const listQuery = pagination.extend({ status: z.string().optional() });

module.exports = { verificationDecision, moderationDecision, safetyHold, listQuery };
