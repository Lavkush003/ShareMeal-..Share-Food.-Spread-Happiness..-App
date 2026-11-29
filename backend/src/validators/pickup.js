'use strict';

const { z, isoDate, positiveInt } = require('./common');

const createPickup = z.object({
  requestId: z.string().regex(/^[a-fA-F0-9]{24}$/),
  scheduledAt: isoDate,
  contactPerson: z.string().min(2).max(100),
  collectionInstructions: z.string().min(2).max(1000)
});

const schedulePickup = createPickup.omit({ requestId: true });

const ngoReady = z.object({
  volunteerName: z.string().min(2).max(100),
  volunteerPhone: z.string().regex(/^[0-9]{10}$/),
  note: z.string().max(500).optional().nullable()
});

const donorReady = z.object({
  contactPerson: z.string().min(2).max(100),
  collectionInstructions: z.string().min(2).max(1000),
  note: z.string().max(500).optional().nullable()
});

const confirmCollection = z.object({
  actualCollectedQuantity: positiveInt,
  discrepancyReason: z.string().max(500).optional().nullable(),
  note: z.string().max(500).optional().nullable()
});

const distributionInput = z.object({
  actualReceivedQuantity: positiveInt,
  actualDistributedQuantity: positiveInt,
  beneficiariesServed: positiveInt,
  location: z.string().min(2).max(200),
  notes: z.string().max(1000).optional().nullable(),
  evidenceRefs: z.array(z.string().max(500)).max(8).default([])
}).superRefine((value, ctx) => {
  if (value.actualDistributedQuantity > value.actualReceivedQuantity) {
    ctx.addIssue({
      code: z.ZodIssueCode.custom,
      path: ['actualDistributedQuantity'],
      message: 'Distributed quantity cannot exceed received quantity'
    });
  }
});

const exception = z.object({
  reason: z.enum([
    'MISSED_PICKUP',
    'CANCELLED_PICKUP',
    'DONOR_UNAVAILABLE',
    'NGO_UNABLE_TO_COLLECT',
    'SAFETY_REJECTED',
    'ADDRESS_ISSUE',
    'QUANTITY_MISMATCH',
    'OTHER'
  ]),
  note: z.string().max(500).optional().nullable()
});

module.exports = {
  createPickup,
  schedulePickup,
  ngoReady,
  donorReady,
  confirmCollection,
  distributionInput,
  exception
};
