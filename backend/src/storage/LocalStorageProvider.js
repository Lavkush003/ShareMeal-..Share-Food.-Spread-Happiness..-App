'use strict';

const fs = require('node:fs/promises');
const path = require('node:path');
const crypto = require('node:crypto');
const StorageProvider = require('./StorageProvider');
const env = require('../config/env');
const ApiError = require('../utils/ApiError');

class LocalStorageProvider extends StorageProvider {
  constructor() {
    super();
    if (env.isProduction && !env.storage.allowLocalInProduction) {
      throw new Error('Local storage must be explicitly enabled with durable storage in production');
    }
    this.dir = env.storage.localDir;
    this.baseUrl = env.storage.publicBaseUrl.replace(/\/$/, '');
  }

  async save(buffer, { extension = '.bin' } = {}) {
    await fs.mkdir(this.dir, { recursive: true });
    const safeExtension = /^\.[a-z0-9]{1,5}$/i.test(extension) ? extension : '.bin';
    const storageKey = `${crypto.randomUUID()}${safeExtension.toLowerCase()}`;
    await fs.writeFile(path.join(this.dir, storageKey), buffer, { mode: 0o600 });
    return { storageKey, url: this.baseUrl ? `${this.baseUrl}/${storageKey}` : null };
  }

  async signedReadUrl(storageKey) {
    if (!this.baseUrl) return null;
    return `${this.baseUrl}/${path.basename(storageKey)}`;
  }

  async remove(storageKey) {
    await fs.unlink(path.join(this.dir, path.basename(storageKey))).catch(() => {});
  }
}

module.exports = LocalStorageProvider;
