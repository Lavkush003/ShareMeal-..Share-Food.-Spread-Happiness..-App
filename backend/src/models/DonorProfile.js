'use strict';

const mongoose = require('mongoose');
const { Schema } = mongoose;

const DONOR_TYPES = [
  'INDIVIDUAL',
  'RESTAURANT',
  'HOTEL',
  'CATERER',
  'EVENT_ORGANIZER',
  'WEDDING_ORGANIZER',
  'COLLEGE_MESS',
  'HOSTEL',
  'INSTITUTION',
  'FOOD_PROCESSOR'
];
const DONOR_VERIFICATION_CATEGORIES = [
  'RESTAURANT',
  'HOTEL',
  'WEDDING_ORGANIZER',
  'CATERING_BUSINESS',
  'INSTITUTIONAL_KITCHEN',
  'FOOD_PROCESSING_UNIT'
];
const VERIFICATION_STATUSES = [
  'NOT_SUBMITTED',
  'PENDING',
  'UNDER_REVIEW',
  'VERIFIED',
  'REJECTED',
  'SUSPENDED'
];

const addressSchema = new Schema(
  {
    line1: { type: String, required: true, trim: true },
    city: { type: String, required: true, trim: true },
    state: { type: String, required: true, trim: true },
    pinCode: { type: String, required: true, trim: true },
    latitude: Number,
    longitude: Number
  },
  { _id: false }
);

const donorProfileSchema = new Schema(
  {
    userId: { type: Schema.Types.ObjectId, ref: 'User', required: true, unique: true, index: true },
    fullName: { type: String, required: true, trim: true },
    organizationName: { type: String, trim: true, default: '' },
    category: { type: String, enum: DONOR_TYPES, required: true },
    address: { type: addressSchema, required: true },
    verificationCategory: { type: String, enum: DONOR_VERIFICATION_CATEGORIES, default: null },
    verificationDocumentInfo: { type: String, trim: true, default: '' },
    verificationDocumentIds: [{ type: Schema.Types.ObjectId, ref: 'VerificationDocument' }],
    verificationStatus: { type: String, enum: VERIFICATION_STATUSES, default: 'NOT_SUBMITTED', index: true },
    verificationRejectionReason: { type: String, default: null },
    verificationSubmittedAt: Date,
    verificationReviewedAt: Date
  },
  { timestamps: true, collection: 'donor_profiles' }
);

donorProfileSchema.index({ 'address.city': 1, verificationStatus: 1 });

module.exports = mongoose.model('DonorProfile', donorProfileSchema);
module.exports.DONOR_TYPES = DONOR_TYPES;
module.exports.DONOR_VERIFICATION_CATEGORIES = DONOR_VERIFICATION_CATEGORIES;
module.exports.VERIFICATION_STATUSES = VERIFICATION_STATUSES;
module.exports.addressSchema = addressSchema;
