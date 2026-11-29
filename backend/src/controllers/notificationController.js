'use strict';

const mongoose = require('mongoose');

const ApiError = require('../utils/ApiError');
const Notification = require('../models/Notification');
const { parsePagination, paginated } = require('../utils/http');

function isValidObjectId(value) {
  const text = String(value);
  return /^[a-fA-F0-9]{24}$/.test(text) && mongoose.Types.ObjectId.isValid(text);
}

function isUnreadOnly(value) {
  if (typeof value === 'boolean') return value;
  if (value === undefined || value === null) return false;
  return ['1', 'true', 'yes', 'on'].includes(String(value).toLowerCase());
}

async function list(req, res) {
  const { page, pageSize, skip, limit } = parsePagination(req.query || {});
  const filter = { recipientId: req.auth.userId };
  if (isUnreadOnly(req.query?.unreadOnly)) filter.isRead = false;

  const [items, total] = await Promise.all([
    Notification.find(filter).sort({ createdAt: -1, _id: -1 }).skip(skip).limit(limit),
    Notification.countDocuments(filter)
  ]);
  return res.json(paginated(items, total, page, pageSize));
}

async function markRead(req, res) {
  if (!isValidObjectId(req.params.id)) throw ApiError.notFound('Notification not found');
  const notification = await Notification.findById(req.params.id);
  if (!notification) throw ApiError.notFound('Notification not found');
  if (notification.recipientId.toString() !== String(req.auth.userId)) {
    throw ApiError.forbidden('Ownership check failed');
  }

  if (!notification.isRead) {
    notification.isRead = true;
    notification.readAt = new Date();
    await notification.save();
  }
  return res.json(notification);
}

async function markAllRead(req, res) {
  const result = await Notification.updateMany(
    { recipientId: req.auth.userId, isRead: false },
    { $set: { isRead: true, readAt: new Date() } }
  );
  return res.json({ modifiedCount: result.modifiedCount, matchedCount: result.matchedCount });
}

module.exports = { list, markRead, markAllRead };
