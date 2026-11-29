'use strict';

const mongoose = require('mongoose');
const { Schema } = mongoose;

const COMPLAINT_REASONS = [
  'UNSAFE_FOOD',
  'DAMAGED_PACKAGING',
  'FALSE_DONATION',
  'FAKE_NGO_ACCOUNT',
  'MISSED_COLLECTION',
  'INCORRECT_QUANTITY',
  'INFORMATION_MISUSE'
];
const COMPLAINT_STATUSES = ['OPEN', 'UNDER_REVIEW', 'RESOLVED', 'DISMISSED'];

const complaintEventSchema = new Schema(
  {
    status: { type: String, enum: COMPLAINT_STATUSES, required: true },
    actorId: { type: Schema.Types.ObjectId, ref: 'User', required: true },
    actorRole: { type: String, required: true },
    note: { type: String, default: null },
    at: { type: Date, default: Date.now }
  },
  { _id: true }
);

const complaintSchema = new Schema(
  {
    reporterId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    donationId: { type: Schema.Types.ObjectId, ref: 'FoodDonation', default: null, index: true },
    ngoId: { type: Schema.Types.ObjectId, ref: 'User', default: null, index: true },
    requestId: { type: Schema.Types.ObjectId, ref: 'DonationRequest', default: null },
    reason: { type: String, enum: COMPLAINT_REASONS, required: true, index: true },
    description: { type: String, required: true, trim: true },
    evidenceRefs: [String],
    status: { type: String, enum: COMPLAINT_STATUSES, default: 'OPEN', index: true },
    resolution: { type: String, default: null },
    auditHistory: [complaintEventSchema]
  },
  { timestamps: true, collection: 'complaints' }
);

complaintSchema.index({ reporterId: 1, createdAt: -1 });
complaintSchema.index({ donationId: 1, status: 1 });

complaintSchema.set('toJSON', {
  transform(_doc, ret) {
    ret.id = ret._id.toString();
    delete ret._id;
    delete ret.__v;
    return ret;
  }
});

module.exports = mongoose.model('Complaint', complaintSchema);
module.exports.COMPLAINT_REASONS = COMPLAINT_REASONS;
module.exports.COMPLAINT_STATUSES = COMPLAINT_STATUSES;
