'use strict';

const mongoose = require('mongoose');
const ZodError = require('zod').ZodError;
const multer = require('multer');
const ApiError = require('../utils/ApiError');
const logger = require('../config/logger');
const env = require('../config/env');

function errorHandler(error, _req, res, _next) {
  let normalized = error;

  if (error instanceof ZodError) {
    normalized = ApiError.badRequest('Request validation failed', error.issues);
  } else if (error instanceof multer.MulterError) {
    normalized = ApiError.badRequest(`Upload error: ${error.code}`);
  } else if (error instanceof mongoose.Error.ValidationError) {
    normalized = ApiError.badRequest('Document validation failed', error.errors);
  } else if (error?.code === 11000) {
    normalized = ApiError.conflict('Duplicate value', { keyPattern: error.keyPattern });
  } else if (!(error instanceof ApiError)) {
    logger.error('Unhandled request error', { message: error?.message, stack: error?.stack });
    normalized = env.isProduction
      ? ApiError.internal('Request could not be completed')
      : new ApiError(500, 'INTERNAL_ERROR', error?.message || 'Unknown error');
  }

  res.status(normalized.status).json({
    error: {
      code: normalized.code,
      message: normalized.message,
      details: normalized.details
    }
  });
}

module.exports = { errorHandler };
