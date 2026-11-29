'use strict';

const ApiError = require('../utils/ApiError');

function validate(schema, source = 'body') {
  return (req, _res, next) => {
    const result = schema.safeParse(req[source]);
    if (!result.success) {
      const details = result.error.issues.map((issue) => ({
        path: issue.path.join('.'),
        message: issue.message
      }));
      return next(ApiError.badRequest('Request validation failed', details));
    }
    req[source] = result.data;
    return next();
  };
}

module.exports = { validate };
