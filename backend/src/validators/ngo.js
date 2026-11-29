'use strict';

const { z, address } = require('./common');

const updateNgoProfile = z.object({
  ngoName: z.string().min(2).max(120).optional(),
  registrationNumber: z.string().max(80).optional(),
  contactPersonName: z.string().min(2).max(100).optional(),
  address: address.optional(),
  operatingArea: z.string().min(2).max(120).optional(),
  estimatedDistributionCapacity: z.string().min(2).max(160).optional()
});

const submitVerification = z.object({
  documentInfo: z.string().min(5).max(1000),
  documentRefs: z.array(z.string().max(500)).max(10).default([])
});

module.exports = { updateNgoProfile, submitVerification };
