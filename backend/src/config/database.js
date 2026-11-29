'use strict';

const mongoose = require('mongoose');
const env = require('./env');

let connectionPromise = null;

async function connectDatabase(uri = env.mongoUri, options = {}) {
  if (mongoose.connection.readyState === 1) return mongoose.connection;
  if (connectionPromise) return connectionPromise;

  connectionPromise = mongoose
    .connect(uri, {
      dbName: options.dbName || env.mongoDbName,
      maxPoolSize: options.maxPoolSize || 20,
      serverSelectionTimeoutMS: 10_000
    })
    .then(() => mongoose.connection)
    .finally(() => {
      connectionPromise = null;
    });

  return connectionPromise;
}

async function disconnectDatabase() {
  if (mongoose.connection.readyState !== 0) {
    await mongoose.disconnect();
  }
}

module.exports = { connectDatabase, disconnectDatabase };
