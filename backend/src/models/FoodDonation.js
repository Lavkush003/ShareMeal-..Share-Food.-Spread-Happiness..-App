'use strict';

const mongoose = require('mongoose');
const { addressSchema } = require('./DonorProfile');

const { Schema } = mongoose;

const DONATION_STATUSES = [
  'DRAFT',
  'PUBLISHED',
  'PARTIALLY_ALLOCATED',
  'FULLY_ALLOCATED',
  'PICKUP_SCHEDULED',
  'COLLECTED',
  'DISTRIBUTED',
  'COMPLETED',
  'CANCELLED',
  'WITHDRAWN',
  'EXPIRED',
  'SAFETY_HOLD'
];
const FOOD_CATEGORIES = [
  'COOKED_MEAL',
  'RAW_INGREDIENT',
  'PACKAGED_FOOD',
  'FRUITS_VEGETABLES',
  'BAKERY',
  'DAIRY',
  'OTHER'
];
const FOOD_CLASSIFICATIONS = ['VEGETARIAN', 'NON_VEGETARIAN', 'EGGITARIAN', 'UNSPECIFIED'];
const QUANTITY_UNITS = ['MEALS', 'KG', 'GRAMS', 'LITRES', 'PIECES', 'PACKETS', 'CUSTOM'];

const foodDonationSchema = new Schema(
  {
    donorId: { type: Schema.Types.ObjectId, ref: 'User', required: true, index: true },
    title: { type: String, required: true, trim: true },
    description: { type: String, required: true, trim: true },
    category: { type: String, enum: FOOD_CATEGORIES, required: true, index: true },
    images: [{ type: String }],
    quantity: { type: Number, required: true, min: 1 },
    quantityUnit: { type: String, enum: QUANTITY_UNITS, required: true },
    customQuantityUnit: { type: String, default: null },
    remainingQuantity: { type: Number, required: true, min: 0 },
    classification: { type: String, enum: FOOD_CLASSIFICATIONS, required: true },
    preparedAt: { type: Date, required: true },
    pickupWindowStart: { type: Date, required: true },
    pickupDeadline: { type: Date, required: true, index: true },
    storageConditions: { type: String, required: true, trim: true },
    packaging: { type: String, required: true, trim: true },
    allergenInformation: { type: String, required: true, trim: true },
    foodConditionDeclared: { type: Boolean, required: true },
    address: { type: addressSchema, required: true },
    contactPerson: { type: String, required: true, trim: true },
    contactPhone: { type: String, required: true, trim: true },
    specialInstructions: { type: String, default: null },
    status: { type: String, enum: DONATION_STATUSES, default: 'PUBLISHED', index: true },
    safetyHold: { type: Boolean, default: false, index: true },
    safetyHoldReason: { type: String, default: null },
    safetyHoldAt: Date,
    previousStatusBeforeHold: { type: String, enum: DONATION_STATUSES, default: null },
    location: {
      type: { type: String, enum: ['Point'], default: 'Point' },
      coordinates: { type: [Number], default: [0, 0] }
    },
    version: { type: Number, default: 1 }
  },
  { timestamps: true, collection: 'food_donations' }
);

foodDonationSchema.index({ location: '2dsphere' });
foodDonationSchema.index({ donorId: 1, status: 1 });
foodDonationSchema.index({ status: 1, pickupDeadline: 1 });
foodDonationSchema.index({ 'address.city': 1, status: 1 });

foodDonationSchema.pre('validate', function ensureRemainingQuantity() {
  if (this.remainingQuantity === undefined || this.remainingQuantity === null) {
    this.remainingQuantity = this.quantity;
  }
});

foodDonationSchema.set('toJSON', {
  transform(_doc, ret) {
    ret.id = ret._id.toString();
    delete ret._id;
    delete ret.__v;
    return ret;
  }
});

module.exports = mongoose.model('FoodDonation', foodDonationSchema);
module.exports.DONATION_STATUSES = DONATION_STATUSES;
module.exports.FOOD_CATEGORIES = FOOD_CATEGORIES;
module.exports.FOOD_CLASSIFICATIONS = FOOD_CLASSIFICATIONS;
module.exports.QUANTITY_UNITS = QUANTITY_UNITS;
