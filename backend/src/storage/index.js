'use strict';

const env = require('../config/env');
const LocalStorageProvider = require('./LocalStorageProvider');
const S3StorageProvider = require('./S3StorageProvider');

let instance = null;
const STORAGE_PROVIDERS = ['local', 's3'];

function storageProvider() {
  if (!instance) {
    if (!STORAGE_PROVIDERS.includes(env.storage.provider)) {
      throw new Error(`Unsupported STORAGE_PROVIDER: ${env.storage.provider}`);
    }
    instance = env.storage.provider === 's3' ? new S3StorageProvider() : new LocalStorageProvider();
  }
  return instance;
}

module.exports = { storageProvider, STORAGE_PROVIDERS };
