'use strict';

const bcrypt = require('bcryptjs');
const { createApp } = require('./app');
const { connectDatabase, disconnectDatabase } = require('./config/database');
const env = require('./config/env');
const logger = require('./config/logger');
const User = require('./models/User');

let memoryReplSet = null;

async function connectDatabaseForLocalRun() {
  if (!env.useMemoryDatabase) return connectDatabase();
  const { MongoMemoryReplSet } = require('mongodb-memory-server');
  memoryReplSet = await MongoMemoryReplSet.create({
    replSet: { count: 1, storageEngine: 'wiredTiger' },
    binary: { version: '7.0.14' }
  });
  return connectDatabase(memoryReplSet.getUri(env.mongoDbName), { dbName: env.mongoDbName });
}

async function bootstrapAdmin() {
  if (!env.adminBootstrap.email || !env.adminBootstrap.password) return;
  const existing = await User.findOne({ email: env.adminBootstrap.email.toLowerCase() });
  if (existing) {
    if (existing.role !== 'ADMIN') {
      logger.warn('Bootstrap email exists with a non-admin role; refusing to escalate', {
        email: env.adminBootstrap.email
      });
    }
    return;
  }
  await User.create({
    email: env.adminBootstrap.email.toLowerCase(),
    passwordHash: await bcrypt.hash(env.adminBootstrap.password, env.bcryptRounds),
    role: 'ADMIN',
    displayName: 'ShareMeal Administrator',
    accountStatus: 'ACTIVE'
  });
  logger.info('Bootstrap admin account created');
}

async function start() {
  env.assertProductionConfiguration();
  await connectDatabaseForLocalRun();
  await Promise.all([User.init(), require('./models/DonorProfile').init(), require('./models/NgoProfile').init()]);
  await bootstrapAdmin();

  const app = createApp();
  const server = app.listen(env.port, () => {
    logger.info('ShareMeal API listening', { port: env.port, basePaths: ['/api', '/api/v1'] });
  });

  const shutdown = async (signal) => {
    logger.info('Shutting down', { signal });
    server.close(async () => {
      await disconnectDatabase();
      if (memoryReplSet) await memoryReplSet.stop();
      process.exit(0);
    });
  };

  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));
  return server;
}

if (require.main === module) {
  start().catch((error) => {
    logger.error('Failed to start server', { message: error.message, stack: error.stack });
    process.exit(1);
  });
}

module.exports = { start, bootstrapAdmin };
