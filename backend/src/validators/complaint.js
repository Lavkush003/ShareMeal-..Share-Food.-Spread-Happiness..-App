'use strict';

const { z } = require('./common');

const reportReasons = [
  'UNSAFE_FOOD',
  'DAMAGED_PACKAGING',
  'FALSE_DONATION',
  'FAKE_NGO_ACCOUNT',
  'MISSED_COLLECTION',
  'INCORRECT_QUANTITY',
  'INFORMATION_MISUSE'
];

const createComplaint = z.object({
  reason: z.enum(reportReasons),
  description: z.string().min(5).max(2000),
  donationId: z.string().regex(/^[a-fA-F0-9]{24}$/).optional(),
  ngoId: z.string().regex(/^[a-fA-F0-9]{24}$/).optional(),
  requestId: z.string().regex(/^[a-fA-F0-9]{24}$/).optional(),
  evidenceRefs: z.array(z.string().max(500)).max(8).default([])
}).superRefine((value, ctx) => {
  if (!value.donationId && !value.ngoId) {
    ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['donationId'], message: 'donationId or ngoId is required' });
  }
  if (value.reason === 'FAKE_NGO_ACCOUNT' && !value.ngoId) {
    ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['ngoId'], message: 'ngoId is required for FAKE_NGO_ACCOUNT' });
  }
});

const decision = z.object({ note: z.string().min(3).max(1000) });

module.exports = { createComplaint, decision, reportReasons };
