'use strict';

const Notification = require('../models/Notification');

async function create({ recipientId, type, title, body, requestId, donationId }) {
  return Notification.create({
    recipientId,
    type,
    title,
    body,
    requestId: requestId || null,
    donationId: donationId || null
  });
}

async function createMany(items) {
  if (!items.length) return [];
  return Notification.insertMany(items);
}

module.exports = { create, createMany };
