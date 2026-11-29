'use strict';

const mongoose = require('mongoose');
const { Schema } = mongoose;

const verificationDocumentSchema = new Schema(
  {
    ownerId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    ownerRole: { type: String, enum: ['DONOR', 'NGO'], required: true },
    purpose: { type: String, enum: ['NGO_VERIFICATION', 'DONOR_VERIFICATION'], required: true },
    storageKey: { type: String, required: true },
    originalName: { type: String, required: true },
    mimeType: { type: String, required: true },
    size: { type: Number, required: true, min: 1 },
    accessUrl: { type: String, default: null },
    scanned: { type: Boolean, default: false },
    scanStatus: { type: String, enum: ['PENDING', 'CLEAN', 'INFECTED'], default: 'PENDING' }
  },
  { timestamps: true, collection: 'verification_documents' }
);

verificationDocumentSchema.index({ ownerId: 1, purpose: 1 });

module.exports = mongoose.model('VerificationDocument', verificationDocumentSchema);
