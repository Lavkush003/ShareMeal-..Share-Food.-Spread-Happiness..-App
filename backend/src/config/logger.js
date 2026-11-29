'use strict';

const env = require('./env');

function sanitize(value) {
  if (!value || typeof value !== 'object') return value;
  const copy = { ...value };
  for (const key of Object.keys(copy)) {
    const lower = key.toLowerCase();
    if (
      lower.includes('password') ||
      lower.includes('token') ||
      lower.includes('secret') ||
      lower.includes('authorization')
    ) {
      copy[key] = '[REDACTED]';
    }
  }
  return copy;
}

const logger = {
  info(message, meta) {
    console.log(JSON.stringify({ level: 'info', message, meta: sanitize(meta), env: env.nodeEnv }));
  },
  warn(message, meta) {
    console.warn(JSON.stringify({ level: 'warn', message, meta: sanitize(meta), env: env.nodeEnv }));
  },
  error(message, meta) {
    console.error(JSON.stringify({ level: 'error', message, meta: sanitize(meta), env: env.nodeEnv }));
  }
};

module.exports = logger;
