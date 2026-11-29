'use strict';

const fs = require('node:fs');
const path = require('node:path');

const specPath = path.join(__dirname, '..', 'openapi.yaml');
const failures = [];

function fail(message) {
  failures.push(message);
}

function readSpec() {
  if (!fs.existsSync(specPath)) {
    fail(`Missing ${specPath}`);
    return null;
  }
  return fs.readFileSync(specPath, 'utf8');
}

function componentDefinitions(source) {
  const lines = source.split(/\r?\n/);
  const result = new Map();
  let section = null;
  for (const line of lines) {
    const sectionMatch = /^  (schemas|responses|parameters|securitySchemes):\s*$/.exec(line);
    if (sectionMatch) {
      section = sectionMatch[1];
      result.set(section, new Set());
      continue;
    }
    if (/^  \S/.test(line)) {
      section = null;
    }
    const definitionMatch = section ? /^    ([A-Za-z][A-Za-z0-9]*):\s*$/.exec(line) : null;
    if (definitionMatch) {
      result.get(section).add(definitionMatch[1]);
    }
  }
  return result;
}

function checkRefs(source, defs) {
  const refPattern = /\$ref:\s*'#\/components\/(schemas|responses|parameters|securitySchemes)\/([A-Za-z][A-Za-z0-9]*)'/g;
  for (const match of source.matchAll(refPattern)) {
    const [, section, name] = match;
    if (!defs.get(section)?.has(name)) {
      fail(`Unresolved $ref: #/components/${section}/${name}`);
    }
  }
}

function checkPaths(source) {
  const requiredPaths = [
    '/auth/register',
    '/auth/login',
    '/auth/refresh',
    '/auth/logout',
    '/auth/forgot-password',
    '/auth/reset-password',
    '/auth/me',
    '/users/me/profile',
    '/donations',
    '/donations/my',
    '/donations/{id}',
    '/donations/{id}/cancel',
    '/donations/{id}/requests',
    '/ngos/profile',
    '/ngos/verification',
    '/ngos/verification-status',
    '/ngos/donations/nearby',
    '/requests',
    '/requests/my',
    '/requests/{id}',
    '/requests/{id}/approve',
    '/requests/{id}/reject',
    '/requests/{id}/cancel',
    '/pickups',
    '/pickups/my',
    '/pickups/{id}',
    '/pickups/{id}/confirm',
    '/pickups/{id}/collect',
    '/pickups/{id}/complete',
    '/pickups/{id}/exception',
    '/distributions',
    '/requests/{id}/pickup',
    '/complaints',
    '/complaints/my',
    '/complaints/mine',
    '/complaints/{id}',
    '/admin/ngos/{userId}/approve',
    '/admin/ngos/{userId}/reject',
    '/admin/ngos/{userId}/suspend',
    '/admin/ngos/{userId}/under-review',
    '/admin/complaints',
    '/admin/complaints/{id}/under-review',
    '/admin/complaints/{id}/resolve',
    '/admin/complaints/{id}/dismiss',
    '/admin/donations',
    '/admin/reports',
    '/admin/audit-logs',
    '/uploads/image',
    '/uploads/{storageKey}',
    '/config/food-safety',
    '/notifications',
    '/notifications/{id}/read',
    '/notifications/read-all'
  ];
  for (const route of requiredPaths) {
    if (!source.includes(`\n  ${route}:\n`)) {
      fail(`Missing OpenAPI path: ${route}`);
    }
  }
}

const source = readSpec();
if (source) {
  if (source.includes('\t')) fail('openapi.yaml must not contain tabs');
  if (!source.startsWith('openapi: 3.0.3')) fail('Expected openapi: 3.0.3');
  for (const section of ['info:', 'servers:', 'tags:', 'paths:', 'components:']) {
    if (!source.includes(`\n${section}`) && !source.startsWith(section)) {
      fail(`Missing top-level section: ${section}`);
    }
  }
  const defs = componentDefinitions(source);
  for (const section of ['schemas', 'responses', 'parameters', 'securitySchemes']) {
    if (!defs.get(section)?.size) fail(`Missing components.${section}`);
  }
  checkPaths(source);
  checkRefs(source, defs);
}

if (failures.length > 0) {
  console.error(`OpenAPI check failed with ${failures.length} problem(s):`);
  for (const message of failures) console.error(`- ${message}`);
  process.exitCode = 1;
} else {
  console.log('OpenAPI check passed');
}
