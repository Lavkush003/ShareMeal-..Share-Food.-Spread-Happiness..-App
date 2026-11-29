'use strict';

const mongoose = require('mongoose');
const { Schema } = mongoose;

const NOTIFICATION_TYPES = [
  'NEW_DONATION_REQUEST',
  'REQUEST_APPROVED',
  'REQUEST_REJECTED',
  'REQUEST_CANCELLED',
  'PICKUP_SCHEDULED',
  'PICKUP_REMINDER',
  'DEADLINE_APPROACHING',
  'PICKUP_NGO_READY',
  'PICKUP_DONOR_READY',
  'PICKUP_COLLECTED',
  'COLLECTION_CONFIRMED',
  'DISTRIBUTION_CONFIRMED',
  'PICKUP_EXCEPTION',
  'DONATION_COMPLETED',
  'NGO_VERIFICATION_APPROVED',
  'NGO_VERIFICATION_REJECTED',
  'NGO_VERIFICATION_UNDER_REVIEW',
  'ACCOUNT_SUSPENDED',
  'SAFETY_REPORT_UPDATE'
];

const notificationSchema = new Schema(
  {
    recipientId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    type: { type: String, enum: NOTIFICATION_TYPES, required: true },
    title: { type: String, required: true },
    body: { type: String, required: true },
    requestId: { type: Schema.Types.ObjectId, ref: 'DonationRequest', default: null },
    donationId: { type: Schema.Types.ObjectId, ref: 'FoodDonation', default: null },
    isRead: { type: Boolean, default: false, index: true },
    readAt: Date
  },
  { timestamps: true, collection: 'notifications' }
);

notificationSchema.index({ recipientId: 1, isRead: 1, createdAt: -1 });

notificationSchema.set('toJSON', {
  transform(_doc, ret) {
    ret.id = ret._id.toString();
    delete ret._id;
    delete ret.__v;
    return ret;
  }
});

module.exports = mongoose.model('Notification', notificationSchema);
module.exports.NOTIFICATION_TYPES = NOTIFICATION_TYPES;
