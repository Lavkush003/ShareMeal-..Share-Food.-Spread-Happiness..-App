'use strict';

const { z, isoDate, positiveInt, pagination } = require('./common');

const createRequest = z.object({
  donationId: z.string().regex(/^[a-fA-F0-9]{24}$/),
  requestedQuantity: positiveInt,
  peopleToServe: positiveInt,
  expectedPickupAt: isoDate,
  notes: z.string().max(1000).optional().nullable()
});

const approveRequest = z.object({
  approvedQuantity: positiveInt,
  pickupScheduledTime: isoDate.optional().nullable()
});

const rejectRequest = z.object({
  reason: z.string().min(3).max(300).optional().nullable()
});

const cancelRequest = z.object({
  reason: z.string().max(300).optional().nullable()
});

const requestsQuery = pagination.extend({ status: z.string().optional(), roleContext: z.enum(['ngo', 'donor']).optional() });
const donationRequestsQuery = pagination.extend({ status: z.string().optional() });

module.exports = { createRequest, approveRequest, rejectRequest, cancelRequest, requestsQuery, donationRequestsQuery };
