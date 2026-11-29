'use strict';

const mongoose = require('mongoose');
const { addressSchema, VERIFICATION_STATUSES } = require('./DonorProfile');

const { Schema } = mongoose;

const ngoProfileSchema = new Schema(
  {
    userId: { type: Schema.Types.ObjectId, ref: 'User', required: true, unique: true, index: true },
    ngoName: { type: String, required: true, trim: true },
    registrationNumber: { type: String, trim: true, default: '' },
    contactPersonName: { type: String, required: true, trim: true },
    address: { type: addressSchema, required: true },
    operatingArea: { type: String, required: true, trim: true },
    estimatedDistributionCapacity: { type: String, required: true, trim: true },
    verificationDocumentInfo: { type: String, trim: true, default: '' },
    verificationDocumentIds: [{ type: Schema.Types.ObjectId, ref: 'VerificationDocument' }],
    verificationStatus: { type: String, enum: VERIFICATION_STATUSES, default: 'NOT_SUBMITTED', index: true },
    verificationRejectionReason: { type: String, default: null },
    verificationSubmittedAt: Date,
    verificationReviewedAt: Date,
    location: {
      type: { type: String, enum: ['Point'], default: 'Point' },
      coordinates: { type: [Number], default: [0, 0] }
    }
  },
  { timestamps: true, collection: 'ngo_profiles' }
);

ngoProfileSchema.index({ location: '2dsphere' });
ngoProfileSchema.index({ verificationStatus: 1, 'address.city': 1 });

module.exports = mongoose.model('NgoProfile', ngoProfileSchema);
