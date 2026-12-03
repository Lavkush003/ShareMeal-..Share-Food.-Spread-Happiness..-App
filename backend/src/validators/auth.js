'use strict';

const { z, address, positiveInt } = require('./common');

const password = z
  .string()
  .min(8)
  .max(128)
  .regex(/[A-Z]/, 'Password must contain an uppercase letter')
  .regex(/[a-z]/, 'Password must contain a lowercase letter')
  .regex(/[0-9]/, 'Password must contain a digit');

const registerBase = {
  email: z.string().email().max(254).transform((value) => value.toLowerCase()),
  password,
  displayName: z.string().min(2).max(100),
  phone: z.string().regex(/^[0-9]{10}$/, 'Invalid mobile number')
};

const registerDonor = z.object({
  ...registerBase,
  role: z.literal('DONOR'),
  fullName: z.string().min(2).max(100),
  organizationName: z.string().max(120).optional().default(''),
  category: z.enum([
    'INDIVIDUAL',
    'RESTAURANT',
    'HOTEL',
    'CATERER',
    'EVENT_ORGANIZER',
    'WEDDING_ORGANIZER',
    'COLLEGE_MESS',
    'HOSTEL',
    'INSTITUTION',
    'FOOD_PROCESSOR'
  ]),
  address,
  verificationCategory: z
    .enum([
      'RESTAURANT',
      'HOTEL',
      'WEDDING_ORGANIZER',
      'CATERING_BUSINESS',
      'INSTITUTIONAL_KITCHEN',
      'FOOD_PROCESSING_UNIT'
    ])
    .optional()
    .nullable(),
  verificationDocumentInfo: z.string().max(500).optional().default('')
});

const registerNgo = z.object({
  ...registerBase,
  role: z.literal('NGO'),
  ngoName: z.string().min(2).max(120),
  registrationNumber: z.string().max(80).optional().default(''),
  contactPersonName: z.string().min(2).max(100),
  address,
  operatingArea: z.string().min(2).max(120),
  estimatedDistributionCapacity: z.string().min(2).max(160),
  verificationDocumentInfo: z.string().max(500).optional().default('')
});

const login = z.object({
  email: z.string().email().transform((value) => value.toLowerCase()),
  password: z.string().min(1).max(128),
  rememberSession: z.boolean().optional().default(true)
});

const refresh = z.object({ refreshToken: z.string().min(20).max(2048) });
const forgotPassword = z.object({ email: z.string().email().transform((value) => value.toLowerCase()) });
const resetPassword = z.object({
  token: z.string().min(20).max(512),
  password
});

module.exports = {
  password,
  registerDonor,
  registerNgo,
  login,
  refresh,
  forgotPassword,
  resetPassword,
  registerSchema: z.discriminatedUnion('role', [registerDonor, registerNgo])
};
