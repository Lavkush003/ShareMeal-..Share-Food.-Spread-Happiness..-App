'use strict';

const { z } = require('zod');

const objectId = z.string().regex(/^[a-fA-F0-9]{24}$/, 'Invalid object id');
const isoDate = z.coerce.date();
const positiveInt = z.number().int().positive();

const address = z.object({
  line1: z.string().min(2).max(180),
  city: z.string().min(2).max(80),
  state: z.string().min(2).max(80),
  pinCode: z.string().regex(/^[1-9][0-9]{5}$/, 'Invalid PIN code'),
  latitude: z.number().min(-90).max(90).optional().nullable(),
  longitude: z.number().min(-180).max(180).optional().nullable()
});

const pagination = z.object({
  page: z.coerce.number().int().min(1).default(1),
  pageSize: z.coerce.number().int().min(1).max(100).default(20)
});

module.exports = { z, objectId, isoDate, positiveInt, address, pagination };
