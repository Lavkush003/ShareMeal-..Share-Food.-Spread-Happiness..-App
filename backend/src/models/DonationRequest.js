'use strict';

const mongoose = require('mongoose');
const { Schema } = mongoose;

const REQUEST_STATUSES = [
  'PENDING',
  'APPROVED',
  'REJECTED',
  'CANCELLED',
  'PICKUP_SCHEDULED',
  'COLLECTED',
  'DISTRIBUTED',
  'COMPLETED',
  'EXPIRED'
];

const donationRequestSchema = new Schema(
  {
    donationId: { type: Schema.Types.ObjectId, ref: 'FoodDonation', required: true, index: true },
    donorId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    ngoId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    requestedQuantity: { type: Number, required: true, min: 1 },
    approvedQuantity: { type: Number, default: null, min: 0 },
    peopleToServe: { type: Number, default: null, min: 1 },
    expectedPickupAt: { type: Date, default: null },
    notes: { type: String, default: null },
    status: { type: String, enum: REQUEST_STATUSES, default: 'PENDING', index: true },
    rejectionReason: { type: String, default: null },
    idempotencyKey: { type: String, default: null, index: true },
    activeKey: { type: String, default: null },
    pickupScheduledTime: { type: Date, default: null },
    completedAt: Date,
    version: { type: Number, default: 1 }
  },
  { timestamps: true, collection: 'donation_requests' }
);

donationRequestSchema.index({ donationId: 1, ngoId: 1, status: 1 });
donationRequestSchema.index({ ngoId: 1, createdAt: -1 });
donationRequestSchema.index({ donorId: 1, createdAt: -1 });
donationRequestSchema.index({ idempotencyKey: 1, ngoId: 1 });
donationRequestSchema.index(
  { activeKey: 1 },
  { unique: true, partialFilterExpression: { activeKey: { $type: 'string' } } }
);

donationRequestSchema.set('toJSON', {
  transform(_doc, ret) {
    ret.id = ret._id.toString();
    delete ret._id;
    delete ret.__v;
    return ret;
  }
});

module.exports = mongoose.model('DonationRequest', donationRequestSchema);
module.exports.REQUEST_STATUSES = REQUEST_STATUSES;
module.exports.ACTIVE_REQUEST_STATUSES = ['PENDING', 'APPROVED', 'PICKUP_SCHEDULED', 'COLLECTED', 'DISTRIBUTED'];
