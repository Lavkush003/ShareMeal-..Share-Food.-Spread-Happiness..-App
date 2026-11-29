'use strict';

class StorageProvider {
  async save() {
    throw new Error('StorageProvider.save must be implemented');
  }

  async signedReadUrl() {
    throw new Error('StorageProvider.signedReadUrl must be implemented');
  }

  async remove() {
    throw new Error('StorageProvider.remove must be implemented');
  }
}

module.exports = StorageProvider;
