'use strict';

const { z, address } = require('./common');
const { DONOR_TYPES } = require('../models/DonorProfile');

const profileUpdate = z
  .object({
    displayName: z.string().min(2).max(80).optional(),
    mobile: z.string().max(20).optional(),
    organizationName: z.string().max(120).optional(),
    donorCategory: z.enum(DONOR_TYPES).optional(),
    address: address.optional(),
    ngoName: z.string().min(2).max(120).optional(),
    registrationNumber: z.string().max(80).optional(),
    contactPersonName: z.string().min(2).max(100).optional(),
    operatingArea: z.string().min(2).max(120).optional(),
    estimatedDistributionCapacity: z.string().min(2).max(160).optional()
  })
  .refine((value) => Object.values(value).some((entry) => entry !== undefined), {
    message: 'At least one profile field is required'
  });

module.exports = { profileUpdate };
