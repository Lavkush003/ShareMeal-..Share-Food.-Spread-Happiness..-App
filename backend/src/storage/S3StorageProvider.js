'use strict';

const crypto = require('node:crypto');
const {
  S3Client,
  PutObjectCommand,
  DeleteObjectCommand
} = require('@aws-sdk/client-s3');
const { getSignedUrl } = require('@aws-sdk/s3-request-presigner');
const StorageProvider = require('./StorageProvider');
const env = require('../config/env');
const ApiError = require('../utils/ApiError');

class S3StorageProvider extends StorageProvider {
  constructor() {
    super();
    if (!env.storage.s3Bucket) throw new Error('S3_BUCKET is required for S3 storage');
    this.bucket = env.storage.s3Bucket;
    this.client = new S3Client({
      region: env.storage.s3Region,
      endpoint: env.storage.s3Endpoint || undefined,
      forcePathStyle: env.storage.s3ForcePathStyle,
      credentials:
        env.storage.s3AccessKeyId && env.storage.s3SecretAccessKey
          ? {
              accessKeyId: env.storage.s3AccessKeyId,
              secretAccessKey: env.storage.s3SecretAccessKey
            }
          : undefined
    });
  }

  async save(buffer, { extension = '.bin', mimeType = 'application/octet-stream' } = {}) {
    const safeExtension = /^\.[a-z0-9]{1,5}$/i.test(extension) ? extension.toLowerCase() : '.bin';
    const storageKey = `uploads/${new Date().toISOString().slice(0, 10)}/${crypto.randomUUID()}${safeExtension}`;
    await this.client.send(
      new PutObjectCommand({
        Bucket: this.bucket,
        Key: storageKey,
        Body: buffer,
        ContentType: mimeType,
        ServerSideEncryption: 'AES256'
      })
    );
    return { storageKey, url: null };
  }

  async signedReadUrl(storageKey) {
    const { GetObjectCommand } = require('@aws-sdk/client-s3');
    return getSignedUrl(
      this.client,
      new GetObjectCommand({ Bucket: this.bucket, Key: storageKey }),
      { expiresIn: env.storage.s3SignedUrlTtl }
    );
  }

  async remove(storageKey) {
    await this.client.send(new DeleteObjectCommand({ Bucket: this.bucket, Key: storageKey }));
  }
}

module.exports = S3StorageProvider;
