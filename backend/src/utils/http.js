'use strict';

const ApiError = require('./ApiError');

function asyncHandler(handler) {
  return (req, res, next) => Promise.resolve(handler(req, res, next)).catch(next);
}

function parsePagination(query) {
  const page = Math.max(1, Number.parseInt(query.page ?? '1', 10) || 1);
  const requested = Number.parseInt(query.pageSize ?? '20', 10) || 20;
  const pageSize = Math.min(100, Math.max(1, requested));
  return { page, pageSize, skip: (page - 1) * pageSize, limit: pageSize };
}

function paginated(items, total, page, pageSize) {
  return { items, page, pageSize, total };
}

function requireFields(body, fields) {
  const missing = fields.filter((field) => body?.[field] === undefined || body?.[field] === null || body?.[field] === '');
  if (missing.length) throw ApiError.badRequest(`Missing required fields: ${missing.join(', ')}`);
}

function toObjectId(value) {
  return String(value);
}

module.exports = { asyncHandler, parsePagination, paginated, requireFields, toObjectId };
