'use strict';

const mongoose = require('mongoose');

const { Schema } = mongoose;

const USER_ROLES = ['DONOR', 'NGO', 'ADMIN'];
const ACCOUNT_STATUSES = ['ACTIVE', 'SUSPENDED'];

const userSchema = new Schema(
  {
    email: { type: String, required: true, unique: true, lowercase: true, trim: true, index: true },
    phone: { type: String, trim: true, default: '' },
    passwordHash: { type: String, required: true, select: false },
    role: { type: String, required: true, enum: USER_ROLES, index: true },
    displayName: { type: String, required: true, trim: true },
    accountStatus: { type: String, enum: ACCOUNT_STATUSES, default: 'ACTIVE', index: true },
    donorProfileId: { type: Schema.Types.ObjectId, ref: 'DonorProfile' },
    ngoProfileId: { type: Schema.Types.ObjectId, ref: 'NgoProfile' },
    lastLoginAt: Date,
    passwordChangedAt: Date,
    deletedAt: Date
  },
  { timestamps: true, collection: 'users' }
);

userSchema.set('toJSON', {
  transform(_doc, ret) {
    delete ret.passwordHash;
    ret.id = ret._id.toString();
    delete ret._id;
    delete ret.__v;
    return ret;
  }
});

userSchema.index({ role: 1, accountStatus: 1 });
userSchema.index({ createdAt: -1 });

module.exports = mongoose.model('User', userSchema);
module.exports.USER_ROLES = USER_ROLES;
module.exports.ACCOUNT_STATUSES = ACCOUNT_STATUSES;
