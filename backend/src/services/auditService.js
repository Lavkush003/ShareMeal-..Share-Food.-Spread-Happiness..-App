'use strict';

const AuditLog = require('../models/AuditLog');

async function record({ actorId, actorRole, action, targetType, targetId, note, metadata, req }) {
  return AuditLog.create({
    actorId,
    actorRole,
    action,
    targetType,
    targetId: String(targetId),
    note: note || null,
    metadata: metadata || {},
    ip: req?.ip || null,
    userAgent: req?.headers?.['user-agent'] || null
  });
}

module.exports = { record };
