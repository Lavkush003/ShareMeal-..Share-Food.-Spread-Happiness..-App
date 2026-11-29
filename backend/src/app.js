'use strict';

const express = require('express');
const helmet = require('helmet');
const cors = require('cors');
const env = require('./config/env');
const logger = require('./config/logger');
const rateLimit = require('./middleware/rateLimit');
const { errorHandler } = require('./middleware/errorHandler');
const ApiError = require('./utils/ApiError');

const authRoutes = require('./routes/authRoutes');
const userRoutes = require('./routes/userRoutes');
const donationRoutes = require('./routes/donationRoutes');
const requestRoutes = require('./routes/requestRoutes');
const ngoRoutes = require('./routes/ngoRoutes');
const pickupRoutes = require('./routes/pickupRoutes');
const complaintRoutes = require('./routes/complaintRoutes');
const adminRoutes = require('./routes/adminRoutes');
const uploadRoutes = require('./routes/uploadRoutes');
const configRoutes = require('./routes/configRoutes');
const notificationRoutes = require('./routes/notificationRoutes');
const distributionRoutes = require('./routes/distributionRoutes');
const { idempotency } = require('./middleware/idempotency');

function createApp() {
  const app = express();

  app.set('trust proxy', env.trustProxy);
  app.disable('x-powered-by');
  app.use(helmet());
  app.use(
    cors({
      origin: env.corsOrigins.length ? env.corsOrigins : false,
      credentials: true,
      exposedHeaders: ['RateLimit-Limit', 'RateLimit-Remaining']
    })
  );
  app.use(express.json({ limit: '1mb' }));
  app.use(express.urlencoded({ extended: false, limit: '1mb' }));
  app.use(rateLimit.standard);

  app.get('/health', (_req, res) => {
    res.json({ status: 'ok', service: 'sharemeal-api', environment: env.nodeEnv });
  });

  const api = express.Router();

  api.use(idempotency);
  api.use('/auth', rateLimit.auth, authRoutes);
  api.use('/users', userRoutes);
  api.use('/config', configRoutes);
  api.use('/donations', donationRoutes);
  api.use('/requests', requestRoutes);
  api.use('/ngos', ngoRoutes);
  api.use('/pickups', pickupRoutes);
  api.use('/complaints', complaintRoutes);
  api.use('/admin', adminRoutes);
  api.use('/uploads', uploadRoutes);
  api.use('/notifications', notificationRoutes);
  api.use('/distributions', distributionRoutes);

  api.use(requestRoutes.legacyRouter);
  api.use(pickupRoutes.legacyRouter);

  api.use((_req, _res, next) => next(ApiError.notFound('Endpoint not found')));

  app.use('/api', api);
  app.use('/api/v1', api);
  app.use(errorHandler);

  logger.info('Express app initialized', { corsOrigins: env.corsOrigins });
  return app;
}

module.exports = { createApp };
