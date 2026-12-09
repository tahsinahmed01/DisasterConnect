if (!process.env.DATABASE_URL) {
  process.env.DATABASE_URL = 'postgres://disasterconnect:disasterconnect@127.0.0.1:5433/disasterconnect';
}
if (!process.env.JWT_ACCESS_SECRET) {
  process.env.JWT_ACCESS_SECRET = 'unit-test-access-secret-placeholder';
}
process.env.NODE_ENV = 'test';
process.env.LOG_LEVEL = 'error';

const { calculatePriorityScore, CATEGORY_WEIGHTS } = require('../../src/modules/reports/priority');
const { isTransitionAllowed } = require('../../src/modules/reports/reports.service');

describe('Priority Engine (calculatePriorityScore)', () => {
  test('orders base weights cleanly: medical/fire > flood > missing_person > road_blockage > other', () => {
    const score = (category) => calculatePriorityScore({ category, ageMinutes: 0, nearbyCount: 0 });
    expect(score('medical')).toBe(CATEGORY_WEIGHTS.medical);
    expect(score('fire')).toBe(CATEGORY_WEIGHTS.fire);
    expect(score('medical')).toBeGreaterThan(score('flood'));
    expect(score('flood')).toBeGreaterThan(score('missing_person'));
    expect(score('missing_person')).toBeGreaterThan(score('road_blockage'));
    expect(score('road_blockage')).toBeGreaterThan(score('other'));
  });

  test('adds age bonus (+1 per 15 min, capped at 25) and cluster bonus (+5 per nearby, capped at 25)', () => {
    expect(calculatePriorityScore({ category: 'flood', ageMinutes: 30, nearbyCount: 2 })).toBe(
      35 + 2 + 10,
    );
    // Max caps: age 1000m -> 25, nearby 10 -> 25, total 35 + 25 + 25 = 85
    expect(calculatePriorityScore({ category: 'flood', ageMinutes: 1000, nearbyCount: 10 })).toBe(85);
    // Clamped at 100 even with maximum bonuses
    expect(calculatePriorityScore({ category: 'medical', ageMinutes: 1000, nearbyCount: 10 })).toBe(100);
  });
});

describe('Report Status Transition Map (isTransitionAllowed)', () => {
  test('allows standard forward workflow steps for volunteer & admin', () => {
    expect(isTransitionAllowed('admin', 'submitted', 'under_review')).toBe(true);
    expect(isTransitionAllowed('admin', 'under_review', 'assigned')).toBe(true);
    expect(isTransitionAllowed('volunteer', 'assigned', 'in_progress')).toBe(true);
    expect(isTransitionAllowed('volunteer', 'in_progress', 'resolved')).toBe(true);
  });

  test('blocks invalid backward or skipped transitions and volunteer admin-only states', () => {
    expect(isTransitionAllowed('admin', 'submitted', 'resolved')).toBe(false);
    expect(isTransitionAllowed('volunteer', 'in_progress', 'submitted')).toBe(false);
    expect(isTransitionAllowed('volunteer', 'submitted', 'flagged')).toBe(false);
    expect(isTransitionAllowed('volunteer', 'submitted', 'rejected')).toBe(false);
    expect(isTransitionAllowed('admin', 'resolved', 'flagged')).toBe(false);
    expect(isTransitionAllowed('admin', 'submitted', 'flagged')).toBe(true);
    expect(isTransitionAllowed('admin', 'under_review', 'rejected')).toBe(true);
  });
});
