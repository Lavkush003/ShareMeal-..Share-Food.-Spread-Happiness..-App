'use strict';

const mongoose = require('mongoose');
const { Schema } = mongoose;

const distributionRecordSchema = new Schema(
  {
    requestId: { type: Schema.Types.ObjectId, ref: 'DonationRequest', required: true, unique: true, index: true },
    donationId: { type: Schema.Types.ObjectId, ref: 'FoodDonation', required: true, index: true },
    ngoId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    actualReceivedQuantity: { type: Number, required: true, min: 0 },
    actualDistributedQuantity: { type: Number, required: true, min: 0 },
    beneficiariesServed: { type: Number, required: true, min: 0 },
    remainingQuantity: { type: Number, required: true, min: 0 },
    location: { type: String, required: true, trim: true },
    notes: { type: String, default: null },
    evidenceRefs: [String],
    distributedAt: { type: Date, required: true }
  },
  { timestamps: true, collection: 'distribution_records' }
);

module.exports = mongoose.model('DistributionRecord', distributionRecordSchema);
