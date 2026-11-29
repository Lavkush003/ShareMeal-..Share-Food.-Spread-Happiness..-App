'use strict';

const { z, address, isoDate, positiveInt, pagination } = require('./common');

const donationShape = z.object({
  title: z.string().min(3).max(140),
  description: z.string().min(3).max(2000),
  category: z.enum(['COOKED_MEAL', 'RAW_INGREDIENT', 'PACKAGED_FOOD', 'FRUITS_VEGETABLES', 'BAKERY', 'DAIRY', 'OTHER']),
  images: z.array(z.string().max(500)).max(8).default([]),
  quantity: positiveInt,
  quantityUnit: z.enum(['MEALS', 'KG', 'GRAMS', 'LITRES', 'PIECES', 'PACKETS', 'CUSTOM']),
  customQuantityUnit: z.string().max(40).optional().nullable(),
  classification: z.enum(['VEGETARIAN', 'NON_VEGETARIAN', 'EGGITARIAN', 'UNSPECIFIED']),
  preparedAt: isoDate,
  pickupWindowStart: isoDate,
  pickupDeadline: isoDate,
  storageConditions: z.string().min(2).max(300),
  packaging: z.string().min(2).max(300),
  allergenInformation: z.string().min(1).max(500),
  foodConditionDeclared: z.literal(true),
  address,
  contactPerson: z.string().min(2).max(100),
  contactPhone: z.string().regex(/^[0-9]{10}$/),
  specialInstructions: z.string().max(1000).optional().nullable()
});

const createDonation = donationShape.superRefine((value, ctx) => {
  const prepared = value.preparedAt.getTime();
  const windowStart = value.pickupWindowStart.getTime();
  const deadline = value.pickupDeadline.getTime();
  if (prepared >= windowStart) {
    ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['pickupWindowStart'], message: 'Pickup window must start after preparation' });
  }
  if (windowStart >= deadline) {
    ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['pickupDeadline'], message: 'Pickup deadline must be after window start' });
  }
});

const updateDonation = donationShape.partial().superRefine((value, ctx) => {
  if (value.preparedAt && value.pickupWindowStart && value.preparedAt >= value.pickupWindowStart) {
    ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['pickupWindowStart'], message: 'Pickup window must start after preparation' });
  }
  if (value.pickupWindowStart && value.pickupDeadline && value.pickupWindowStart >= value.pickupDeadline) {
    ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['pickupDeadline'], message: 'Pickup deadline must be after window start' });
  }
});

const nearbyQuery = pagination.extend({
  latitude: z.coerce.number().min(-90).max(90),
  longitude: z.coerce.number().min(-180).max(180),
  radiusKm: z.coerce.number().min(0.1).max(100).default(25),
  category: z.string().optional(),
  classification: z.string().optional(),
  city: z.string().optional(),
  maxDeadlineHours: z.coerce.number().int().min(1).max(720).optional()
});

const myDonationsQuery = pagination.extend({
  status: z.string().optional()
});

module.exports = { createDonation, updateDonation, nearbyQuery, myDonationsQuery };
