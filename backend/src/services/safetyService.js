'use strict';

const env = require('../config/env');

const WARNING_CODES = Object.freeze({
  MISSING_PREPARATION_INFO: 'MISSING_PREPARATION_INFO',
  MISSING_STORAGE_INFO: 'MISSING_STORAGE_INFO',
  MISSING_PACKAGING_INFO: 'MISSING_PACKAGING_INFO',
  COMPLETE_DECLARATION_REQUIRED: 'COMPLETE_DECLARATION_REQUIRED',
  ALLERGEN_INFORMATION_MISSING: 'ALLERGEN_INFORMATION_MISSING',
  EXPIRED_COLLECTION_DEADLINE: 'EXPIRED_COLLECTION_DEADLINE',
  UNSAFE_FOOD_REPORTED: 'UNSAFE_FOOD_REPORTED',
  DAMAGED_PACKAGING_REPORTED: 'DAMAGED_PACKAGING_REPORTED',
  ADMINISTRATIVE_BLOCK: 'ADMINISTRATIVE_BLOCK',
  WITHDRAWN: 'WITHDRAWN',
  CONFIGURED_DURATION_EXCEEDED: 'CONFIGURED_DURATION_EXCEEDED',
  BLOCKED_STORAGE_CONDITION: 'BLOCKED_STORAGE_CONDITION'
});

function config() {
  return {
    ruleSource: env.foodSafety.ruleSource,
    ruleVersion: env.foodSafety.ruleVersion,
    maxHoursByStorageCondition: env.foodSafety.maxHoursByStorageCondition,
    blockedStorageTerms: env.foodSafety.blockedStorageTerms
  };
}

function warning(code, message, severity = 'WARNING') {
  return { code, message, severity };
}

function evaluateDonation(donation, reports = [], now = Date.now()) {
  const warnings = [];
  const blocked = () => warnings.some((item) => item.severity === 'BLOCK');

  if (!donation.preparedAt) {
    warnings.push(warning(WARNING_CODES.MISSING_PREPARATION_INFO, 'Preparation time is missing.'));
  }
  if (!String(donation.storageConditions || '').trim()) {
    warnings.push(warning(WARNING_CODES.MISSING_STORAGE_INFO, 'Storage conditions are missing.'));
  }
  if (!String(donation.packaging || '').trim()) {
    warnings.push(warning(WARNING_CODES.MISSING_PACKAGING_INFO, 'Packaging information is missing.'));
  }
  if (!donation.foodConditionDeclared) {
    warnings.push(
      warning(WARNING_CODES.COMPLETE_DECLARATION_REQUIRED, 'Complete food condition declaration is required.', 'BLOCK')
    );
  }
  if (!String(donation.allergenInformation || '').trim()) {
    warnings.push(warning(WARNING_CODES.ALLERGEN_INFORMATION_MISSING, 'Allergen information is missing.'));
  }
  if (donation.pickupDeadline && new Date(donation.pickupDeadline).getTime() <= now) {
    warnings.push(
      warning(WARNING_CODES.EXPIRED_COLLECTION_DEADLINE, 'Collection deadline has passed.', 'BLOCK')
    );
  }
  if (['WITHDRAWN', 'CANCELLED'].includes(donation.status)) {
    warnings.push(warning(WARNING_CODES.WITHDRAWN, 'This donation is no longer available.', 'BLOCK'));
  }
  if (donation.safetyHold) {
    warnings.push(
      warning(WARNING_CODES.ADMINISTRATIVE_BLOCK, 'This donation is under administrative review.', 'BLOCK')
    );
  }

  const activeReports = reports.filter((report) => ['OPEN', 'UNDER_REVIEW'].includes(report.status));
  if (activeReports.some((report) => report.reason === 'UNSAFE_FOOD')) {
    warnings.push(warning(WARNING_CODES.UNSAFE_FOOD_REPORTED, 'An unsafe-food complaint is open.', 'BLOCK'));
  }
  if (activeReports.some((report) => report.reason === 'DAMAGED_PACKAGING')) {
    warnings.push(warning(WARNING_CODES.DAMAGED_PACKAGING_REPORTED, 'A packaging complaint is open.', 'BLOCK'));
  }

  const storage = String(donation.storageConditions || '').trim().toLowerCase();
  const terms = env.foodSafety.blockedStorageTerms
    .map((term) => String(term).trim().toLowerCase())
    .filter(Boolean);
  if (storage && terms.some((term) => storage.includes(term))) {
    warnings.push(warning(WARNING_CODES.BLOCKED_STORAGE_CONDITION, 'Storage condition is blocked by safety config.', 'BLOCK'));
  }

  if (donation.preparedAt && storage) {
    const matchedHours = Object.entries(env.foodSafety.maxHoursByStorageCondition).find(([key]) =>
      storage.includes(String(key).trim().toLowerCase())
    );
    if (matchedHours) {
      const maxHours = Number(matchedHours[1]);
      const ageHours = (now - new Date(donation.preparedAt).getTime()) / 3_600_000;
      if (Number.isFinite(maxHours) && maxHours > 0 && ageHours > maxHours) {
        warnings.push(
          warning(
            WARNING_CODES.CONFIGURED_DURATION_EXCEEDED,
            `Configured duration exceeded for rule source ${env.foodSafety.ruleSource}.`,
            'BLOCK'
          )
        );
      }
    }
  }

  return {
    ruleSource: env.foodSafety.ruleSource,
    ruleVersion: env.foodSafety.ruleVersion,
    warnings,
    isRequestBlocked: blocked()
  };
}

module.exports = { WARNING_CODES, config, evaluateDonation };
