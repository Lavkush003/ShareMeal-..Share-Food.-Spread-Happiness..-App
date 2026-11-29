'use strict';

const mongoose = require('mongoose');
const { Schema } = mongoose;

const PICKUP_STATUSES = [
  'SCHEDULED',
  'NGO_READY',
  'DONOR_READY',
  'READY',
  'IN_PROGRESS',
  'COLLECTED',
  'DISTRIBUTED',
  'COMPLETED',
  'CANCELLED',
  'MISSED',
  'FAILED',
  'DONOR_UNAVAILABLE',
  'NGO_UNABLE_TO_COLLECT',
  'SAFETY_REJECTED'
];
const PICKUP_EXCEPTION_REASONS = [
  'DONOR_UNAVAILABLE',
  'NGO_UNABLE_TO_COLLECT',
  'SAFETY_REJECTED',
  'ADDRESS_ISSUE',
  'QUANTITY_MISMATCH',
  'OTHER',
  'MISSED_PICKUP',
  'CANCELLED_PICKUP'
];

const pickupEventSchema = new Schema(
  {
    status: { type: String, enum: PICKUP_STATUSES, required: true },
    stage: { type: String, required: true },
    actorId: { type: Schema.Types.ObjectId, ref: 'User', required: true },
    actorRole: { type: String, required: true },
    note: { type: String, default: null },
    quantity: { type: Number, default: null },
    at: { type: Date, default: Date.now }
  },
  { _id: true }
);

const pickupSchema = new Schema(
  {
    requestId: { type: Schema.Types.ObjectId, ref: 'DonationRequest', required: true, unique: true, index: true },
    donationId: { type: Schema.Types.ObjectId, ref: 'FoodDonation', required: true, index: true },
    donorId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    ngoId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    scheduledAt: { type: Date, required: true },
    contactPerson: { type: String, required: true },
    collectionInstructions: { type: String, required: true },
    volunteerName: { type: String, default: '' },
    volunteerPhone: { type: String, default: '' },
    expectedQuantity: { type: Number, required: true, min: 1 },
    status: { type: String, enum: PICKUP_STATUSES, default: 'SCHEDULED', index: true },
    ngoReadyAt: Date,
    donorReadyAt: Date,
    collectedAt: Date,
    actualCollectedQuantity: { type: Number, default: null, min: 0 },
    quantityDiscrepancy: { type: Number, default: null },
    discrepancyReason: { type: String, default: null },
    exceptionReason: { type: String, enum: PICKUP_EXCEPTION_REASONS, default: null },
    exceptionNote: { type: String, default: null },
    distributionConfirmedAt: Date,
    actualReceivedQuantity: { type: Number, default: null, min: 0 },
    actualDistributedQuantity: { type: Number, default: null, min: 0 },
    beneficiariesServed: { type: Number, default: null, min: 0 },
    distributionLocation: { type: String, default: null },
    distributionNotes: { type: String, default: null },
    remainingDistributionQuantity: { type: Number, default: null, min: 0 },
    evidenceRefs: [String],
    completedAt: Date,
    history: [pickupEventSchema],
    version: { type: Number, default: 1 }
  },
  { timestamps: true, collection: 'pickups' }
);

pickupSchema.index({ donorId: 1, status: 1 });
pickupSchema.index({ ngoId: 1, status: 1 });
pickupSchema.index({ scheduledAt: 1, status: 1 });

pickupSchema.set('toJSON', {
  transform(_doc, ret) {
    ret.id = ret._id.toString();
    delete ret._id;
    delete ret.__v;
    return ret;
  }
});

module.exports = mongoose.model('Pickup', pickupSchema);
module.exports.PICKUP_STATUSES = PICKUP_STATUSES;
module.exports.PICKUP_EXCEPTION_REASONS = PICKUP_EXCEPTION_REASONS;
