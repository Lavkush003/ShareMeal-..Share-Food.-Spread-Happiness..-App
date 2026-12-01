'use strict';

const path = require('node:path');
const dotenv = require('dotenv');

dotenv.config({ path: path.resolve(__dirname, '..', '..', '.env') });

function integer(name, fallback) {
  const value = Number.parseInt(process.env[name] ?? '', 10);
  return Number.isFinite(value) ? value : fallback;
}

function boolean(name, fallback = false) {
  const value = process.env[name];
  if (value === undefined || value === '') return fallback;
  return ['1', 'true', 'yes', 'on'].includes(value.toLowerCase());
}

function json(name, fallback) {
  const value = process.env[name];
  if (!value) return fallback;
  try {
    return JSON.parse(value);
  } catch {
    return fallback;
  }
}

const DEFAULT_ACCESS_SECRET = 'dev-access-secret-change-me';
const DEFAULT_REFRESH_SECRET = 'dev-refresh-secret-change-me';

const env = {
  nodeEnv: process.env.NODE_ENV || 'development',
  port: integer('PORT', 3000),
  mongoUri: process.env.MONGODB_URI || 'mongodb://127.0.0.1:27017/sharemeal',
  mongoDbName: process.env.MONGODB_DB_NAME || 'sharemeal',
  useMemoryDatabase: boolean('SHARE_MEAL_USE_MEMORY_DB', false),
  allowSelfSignedCerts: boolean('ALLOW_SELF_SIGNED_CERTS', (process.env.NODE_ENV || 'development') !== 'production'),
  jwtAccessSecret: process.env.JWT_ACCESS_SECRET || DEFAULT_ACCESS_SECRET,
  jwtRefreshSecret: process.env.JWT_REFRESH_SECRET || DEFAULT_REFRESH_SECRET,
  accessTokenTtl: process.env.ACCESS_TOKEN_TTL || '15m',
  refreshTokenTtl: process.env.REFRESH_TOKEN_TTL || '30d',
  passwordResetTtl: process.env.PASSWORD_RESET_TTL || '30m',
  bcryptRounds: integer('BCRYPT_ROUNDS', 12),
  corsOrigins: (process.env.CORS_ORIGINS || '')
    .split(',')
    .map((value) => value.trim())
    .filter(Boolean),
  trustProxy: integer('TRUST_PROXY', 1),
  rateLimitWindowMs: integer('RATE_LIMIT_WINDOW_MS', 900_000),
  rateLimitMax: integer('RATE_LIMIT_MAX', 300),
  authRateLimitMax: integer('AUTH_RATE_LIMIT_MAX', 20),
  storage: {
    provider: (process.env.STORAGE_PROVIDER || 'local').toLowerCase(),
    localDir: path.resolve(
      process.cwd(),
      process.env.STORAGE_LOCAL_DIR || 'backend/src/uploads/storage'
    ),
    publicBaseUrl: process.env.STORAGE_PUBLIC_BASE_URL || '',
    allowLocalInProduction: boolean('ALLOW_LOCAL_STORAGE_IN_PRODUCTION', false),
    maxBytes: integer('STORAGE_MAX_BYTES', 5 * 1024 * 1024),
    s3Region: process.env.S3_REGION || 'ap-south-1',
    s3Bucket: process.env.S3_BUCKET || '',
    s3AccessKeyId: process.env.S3_ACCESS_KEY_ID || '',
    s3SecretAccessKey: process.env.S3_SECRET_ACCESS_KEY || '',
    s3Endpoint: process.env.S3_ENDPOINT || '',
    s3ForcePathStyle: boolean('S3_FORCE_PATH_STYLE', false),
    s3SignedUrlTtl: integer('S3_SIGNED_URL_TTL', 900)
  },
  foodSafety: {
    ruleSource: process.env.FOOD_SAFETY_RULE_SOURCE || 'NONE_CONFIGURED',
    ruleVersion: process.env.FOOD_SAFETY_RULE_VERSION || '0',
    maxHoursByStorageCondition: json('FOOD_SAFETY_MAX_HOURS_JSON', {}),
    blockedStorageTerms: json('FOOD_SAFETY_BLOCKED_TERMS_JSON', [])
  },
  emailProvider: process.env.EMAIL_PROVIDER || 'none',
  adminBootstrap: {
    email: process.env.ADMIN_BOOTSTRAP_EMAIL || '',
    password: process.env.ADMIN_BOOTSTRAP_PASSWORD || ''
  },
  isProduction: (process.env.NODE_ENV || 'development') === 'production'
};

function assertProductionConfiguration() {
  if (!env.isProduction) return;

  const problems = [];
  if (!env.mongoUri.startsWith('mongodb')) {
    problems.push('MONGODB_URI must be a MongoDB URI');
  }
  if (/localhost|127\.0\.0\.1/.test(env.mongoUri)) {
    problems.push('MONGODB_URI must not point to localhost');
  }
  if (
    !env.jwtAccessSecret ||
    env.jwtAccessSecret === DEFAULT_ACCESS_SECRET ||
    env.jwtAccessSecret.length < 32
  ) {
    problems.push('JWT_ACCESS_SECRET must be a unique value of at least 32 characters');
  }
  if (
    !env.jwtRefreshSecret ||
    env.jwtRefreshSecret === DEFAULT_REFRESH_SECRET ||
    env.jwtRefreshSecret.length < 32
  ) {
    problems.push('JWT_REFRESH_SECRET must be a unique value of at least 32 characters');
  }
  if (env.jwtAccessSecret === env.jwtRefreshSecret) {
    problems.push('JWT_ACCESS_SECRET and JWT_REFRESH_SECRET must differ');
  }
  if (env.corsOrigins.length === 0) {
    problems.push('CORS_ORIGINS must contain at least one allowed origin');
  }
  if (env.storage.provider === 'local' && !env.storage.allowLocalInProduction) {
    problems.push('local storage must not be used in production unless explicitly allowed');
  }
  if (
    env.foodSafety.ruleSource === 'NONE_CONFIGURED' ||
    env.foodSafety.ruleVersion === '0' ||
    Object.keys(env.foodSafety.maxHoursByStorageCondition).length === 0 ||
    !Array.isArray(env.foodSafety.blockedStorageTerms) ||
    env.foodSafety.blockedStorageTerms.length === 0
  ) {
    problems.push('food safety rules must be configured in production');
  }
  if (Boolean(env.adminBootstrap.email) !== Boolean(env.adminBootstrap.password)) {
    problems.push('ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD must be set together');
  }

  if (problems.length > 0) {
    throw new Error(`Invalid production configuration: ${problems.join('; ')}`);
  }
}

if (env.allowSelfSignedCerts && process.env.NODE_TLS_REJECT_UNAUTHORIZED === undefined) {
  process.env.NODE_TLS_REJECT_UNAUTHORIZED = '0';
}

module.exports = Object.assign(env, { assertProductionConfiguration });
